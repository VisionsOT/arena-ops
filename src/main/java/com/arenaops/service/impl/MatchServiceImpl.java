package com.arenaops.service.impl;

import com.arenaops.common.BusinessException;
import com.arenaops.common.Constants;
import com.arenaops.common.ErrorCode;
import com.arenaops.common.PageResult;
import com.arenaops.entity.GameMatch;
import com.arenaops.entity.MatchEvent;
import com.arenaops.entity.MatchPlayer;
import com.arenaops.entity.Player;
import com.arenaops.mapper.GameMatchMapper;
import com.arenaops.mapper.MatchEventMapper;
import com.arenaops.mapper.PlayerMapper;
import com.arenaops.service.MatchService;
import com.arenaops.vo.MatchDetailVO;
import com.arenaops.vo.MatchImportResultVO;
import com.arenaops.vo.MatchPlayerVO;
import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 对局查询业务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MatchServiceImpl implements MatchService {

    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 排序字段白名单（防 SQL 注入，BR-19） */
    private static final Map<String, String> SORT_COLUMNS = new HashMap<>();

    static {
        SORT_COLUMNS.put("startTime", "start_time");
        SORT_COLUMNS.put("qualityScore", "quality_score");
        SORT_COLUMNS.put("mmrGap", "mmr_gap");
        SORT_COLUMNS.put("avgMmr", "avg_mmr");
        SORT_COLUMNS.put("durationSec", "duration_sec");
        SORT_COLUMNS.put("id", "id");
    }

    private final GameMatchMapper gameMatchMapper;
    private final PlayerMapper playerMapper;
    private final MatchEventMapper matchEventMapper;

    @Override
    public PageResult<GameMatch> page(String mode, LocalDateTime from, LocalDateTime to,
                                      Integer anomaly, BigDecimal minQuality,
                                      String sort, String order, int page, int size) {
        int pageNum = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), Constants.MAX_PAGE_SIZE);
        String orderBy = resolveOrderBy(sort, order);
        Page<GameMatch> p = PageHelper.startPage(pageNum, pageSize);
        if (orderBy != null) {
            p.setOrderBy(orderBy);
        }
        List<GameMatch> rows = gameMatchMapper.page(trim(mode), from, to, anomaly, minQuality);
        PageInfo<GameMatch> info = new PageInfo<>(rows);
        return PageResult.of(info.getList(), info.getTotal(), pageNum, pageSize);
    }

    @Override
    public MatchDetailVO detail(Long id) {
        GameMatch match = gameMatchMapper.findById(id);
        if (match == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "对局不存在");
        }
        MatchDetailVO vo = new MatchDetailVO();
        vo.setMatch(match);
        List<MatchPlayer> rows = gameMatchMapper.findPlayers(id);
        List<MatchPlayerVO> players = new ArrayList<>(rows.size());
        for (MatchPlayer mp : rows) {
            Player player = playerMapper.findById(mp.getPlayerId());
            players.add(MatchPlayerVO.of(mp, player));
        }
        vo.setPlayers(players);
        return vo;
    }

    @Override
    public PageResult<GameMatch> anomalous(int page, int size) {
        return page(null, null, null, 1, null, null, null, page, size);
    }

    @Override
    public List<MatchEvent> events(Long id) {
        if (gameMatchMapper.findById(id) == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "对局不存在");
        }
        return matchEventMapper.findByMatchId(id);
    }

    @Override
    @Transactional
    public MatchImportResultVO importCsv(MultipartFile file, String datasetVersion) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请上传 CSV 文件");
        }
        if (file.getSize() > 10L * 1024 * 1024) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "CSV 文件不能超过 10MB");
        }
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
        if (!filename.endsWith(".csv") && !contentType.contains("csv")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "只接受 CSV 文件（text/csv）");
        }
        List<GameMatch> valid = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        int total = 0, invalid = 0;
        String versionParam = trim(datasetVersion);
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (headerLine == null) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "CSV 为空");
            }
            if (headerLine.startsWith("\uFEFF")) {
                headerLine = headerLine.substring(1);
            }
            List<String> headers = splitCsvLine(headerLine);
            Map<String, Integer> idx = new HashMap<>();
            for (int i = 0; i < headers.size(); i++) {
                idx.put(headers.get(i).trim(), i);
            }
            for (String required : new String[]{"match_uid", "start_time", "duration_sec", "winning_team"}) {
                if (!idx.containsKey(required)) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "CSV 缺少必需列：" + required);
                }
            }
            String line;
            int lineNo = 1;
            while ((line = reader.readLine()) != null) {
                lineNo++;
                if (line.trim().isEmpty()) {
                    continue;
                }
                total++;
                if (total > 50000) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "单次最多导入 50000 行");
                }
                try {
                    List<String> cols = splitCsvLine(line);
                    String uid = col(cols, idx, "match_uid").trim();
                    if (uid.isEmpty() || uid.length() > 40) {
                        throw new IllegalArgumentException("match_uid 不能为空且不超过 40 字符");
                    }
                    String mode = col(cols, idx, "mode").trim();
                    if (mode.isEmpty()) {
                        mode = "RANKED";
                    }
                    if (mode.length() > 20) {
                        throw new IllegalArgumentException("mode 不超过 20 字符");
                    }
                    String timeStr = col(cols, idx, "start_time").trim().replace('T', ' ');
                    if (timeStr.length() > 19) {
                        timeStr = timeStr.substring(0, 19);
                    }
                    LocalDateTime startTime = LocalDateTime.parse(timeStr, DT);
                    int duration = intOf(col(cols, idx, "duration_sec"), "duration_sec");
                    if (duration <= 0) {
                        throw new IllegalArgumentException("duration_sec 必须大于 0");
                    }
                    int winningTeam = intOf(col(cols, idx, "winning_team"), "winning_team");
                    if (winningTeam != 1 && winningTeam != 2) {
                        throw new IllegalArgumentException("winning_team 只能是 1 或 2");
                    }
                    BigDecimal avgMmr = decimalOf(col(cols, idx, "avg_mmr"), "avg_mmr", BigDecimal.ZERO);
                    BigDecimal mmrGap = decimalOf(col(cols, idx, "mmr_gap"), "mmr_gap", BigDecimal.ZERO);
                    BigDecimal quality = decimalOf(col(cols, idx, "quality_score"), "quality_score", BigDecimal.ZERO);
                    if (avgMmr.signum() < 0 || mmrGap.signum() < 0) {
                        throw new IllegalArgumentException("avg_mmr / mmr_gap 不能为负");
                    }
                    if (quality.compareTo(BigDecimal.ZERO) < 0 || quality.compareTo(BigDecimal.ONE) > 0) {
                        throw new IllegalArgumentException("quality_score 需在 0~1 之间");
                    }
                    String anomalyStr = col(cols, idx, "anomaly_flag").trim();
                    int anomaly = anomalyStr.isEmpty() ? 0 : Integer.parseInt(anomalyStr);
                    if (anomaly != 0 && anomaly != 1) {
                        throw new IllegalArgumentException("anomaly_flag 只能是 0 或 1");
                    }
                    String rowVersion = col(cols, idx, "dataset_version").trim();
                    String version = rowVersion.isEmpty() ? versionParam : rowVersion;

                    GameMatch m = new GameMatch();
                    m.setMatchUid(uid);
                    m.setMode(mode);
                    m.setStartTime(startTime);
                    m.setDurationSec(duration);
                    m.setWinningTeam(winningTeam);
                    m.setAvgMmr(avgMmr);
                    m.setMmrGap(mmrGap);
                    m.setQualityScore(quality);
                    m.setAnomalyFlag(anomaly);
                    m.setDatasetVersion(version);
                    valid.add(m);
                } catch (Exception e) {
                    invalid++;
                    if (errors.size() < 10) {
                        errors.add("第 " + lineNo + " 行：" + e.getMessage());
                    }
                }
            }
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "CSV 读取失败：" + e.getMessage());
        }
        int inserted = 0, skipped = 0;
        for (GameMatch m : valid) {
            int n = gameMatchMapper.insertIgnore(m);
            if (n > 0) {
                inserted++;
            } else {
                skipped++;
            }
        }
        MatchImportResultVO res = new MatchImportResultVO();
        res.setTotal(total);
        res.setInserted(inserted);
        res.setSkipped(skipped);
        res.setInvalid(invalid);
        res.setErrors(errors);
        log.info("对局 CSV 导入完成 total={} inserted={} skipped={} invalid={}", total, inserted, skipped, invalid);
        return res;
    }

    private String col(List<String> cols, Map<String, Integer> idx, String name) {
        Integer i = idx.get(name);
        if (i == null || i < 0 || i >= cols.size()) {
            return "";
        }
        return cols.get(i) == null ? "" : cols.get(i);
    }

    private int intOf(String s, String field) {
        if (s == null || s.trim().isEmpty()) {
            throw new IllegalArgumentException(field + " 不能为空");
        }
        return Integer.parseInt(s.trim());
    }

    private BigDecimal decimalOf(String s, String field, BigDecimal defaultValue) {
        if (s == null || s.trim().isEmpty()) {
            return defaultValue;
        }
        try {
            return new BigDecimal(s.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(field + " 不是合法数字");
        }
    }

    /** 简单 CSV 拆行：支持双引号包裹与 "" 转义 */
    private List<String> splitCsvLine(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cur.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (c == ',' && !inQuotes) {
                out.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        out.add(cur.toString());
        return out;
    }

    private String resolveOrderBy(String sort, String order) {
        String s = trim(sort);
        if (s == null) {
            return null;
        }
        String column = SORT_COLUMNS.get(s);
        if (column == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的排序字段：" + sort);
        }
        String dir = "asc".equalsIgnoreCase(trim(order)) ? "ASC" : "DESC";
        return column + " " + dir + ", id DESC";
    }

    private String trim(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
