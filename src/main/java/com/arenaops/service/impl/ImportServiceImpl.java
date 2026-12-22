package com.arenaops.service.impl;

import com.arenaops.common.BusinessException;
import com.arenaops.common.ErrorCode;
import com.arenaops.common.UserContext;
import com.arenaops.entity.ImportJob;
import com.arenaops.mapper.DatasetMapper;
import com.arenaops.mapper.ImportJobMapper;
import com.arenaops.service.ImportService;
import com.arenaops.vo.ImportPreviewVO;
import com.arenaops.vo.ImportTemplateVO;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 管理员统一 CSV 包：模板 + 预览/校验（不写业务表）。
 * 正式导入放在后续小步（3c）实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ImportServiceImpl implements ImportService {

    private final DatasetMapper datasetMapper;
    private final ImportJobMapper importJobMapper;
    private final ObjectMapper objectMapper;

    private static final Set<String> SUPPORTED_GAMES =
            new HashSet<>(Arrays.asList("LOL", "GENERIC"));
    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter VER_TS = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmssSSS");
    private static final int MAX_ROWS_PER_FILE = 50000;
    private static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    private static final long MAX_PACKAGE_BYTES = 30L * 1024 * 1024;

    @Override
    public ImportTemplateVO template(String gameCode) {
        String game = normalizeGame(gameCode);
        ImportTemplateVO vo = new ImportTemplateVO();
        vo.setGameCode(game);

        ImportTemplateVO.FileTemplate players = new ImportTemplateVO.FileTemplate();
        players.setFileName("players.csv");
        players.setRequiredColumns(Arrays.asList("game_uid", "nickname", "region", "level", "mmr"));
        players.setOptionalColumns(Arrays.asList("mmr_sigma", "matches_played", "win_count",
                "report_count_30d", "status"));
        players.setExampleRows(Arrays.asList(
                "game_uid,nickname,region,level,mmr,mmr_sigma,matches_played,win_count,report_count_30d,status",
                "P0001,玩家001,CN-EAST,30,1800.00,200.00,100,55,0,1"));

        ImportTemplateVO.FileTemplate matches = new ImportTemplateVO.FileTemplate();
        matches.setFileName("matches.csv");
        matches.setRequiredColumns(Arrays.asList("match_uid", "start_time", "duration_sec", "winning_team"));
        matches.setOptionalColumns(Arrays.asList("mode", "avg_mmr", "mmr_gap", "quality_score", "anomaly_flag"));
        matches.setExampleRows(Arrays.asList(
                "match_uid,mode,start_time,duration_sec,winning_team,avg_mmr,mmr_gap,quality_score,anomaly_flag",
                "M000001,RANKED,2026-12-18 20:00:00,1800,1,1800.00,10.00,0.9500,0"));

        ImportTemplateVO.FileTemplate matchPlayers = new ImportTemplateVO.FileTemplate();
        matchPlayers.setFileName("match_players.csv");
        matchPlayers.setRequiredColumns(Arrays.asList("match_uid", "game_uid", "team", "result"));
        matchPlayers.setOptionalColumns(Arrays.asList("role_name", "hero_id", "kills", "deaths", "assists",
                "accuracy", "apm", "damage", "gold", "event_count"));
        matchPlayers.setExampleRows(Arrays.asList(
                "match_uid,game_uid,team,result,role_name,hero_id,kills,deaths,assists,accuracy,apm,damage,gold,event_count",
                "M000001,P0001,1,1,TOP,1,5,2,7,55.00,120,18000,9000,12"));

        vo.getFiles().add(players);
        vo.getFiles().add(matches);
        vo.getFiles().add(matchPlayers);
        return vo;
    }

    @Override
    public ImportPreviewVO preview(String gameCode, String datasetVersion, List<MultipartFile> files) {
        String game = normalizeGame(gameCode);
        if (files == null || files.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请上传 players.csv / matches.csv / match_players.csv 或 zip 包");
        }

        ImportPreviewVO vo = new ImportPreviewVO();
        vo.setGameCode(game);
        List<String> errors = vo.getErrors();
        String version = trim(datasetVersion);
        if (version == null) {
            version = generateVersion(game);
        } else if (version.length() > 32) {
            errors.add("datasetVersion 不能超过 32 字符");
        } else if (datasetMapper.countByVersion(version) > 0) {
            errors.add("数据集版本已存在：" + version);
        }
        vo.setDatasetVersion(version);

        PackageData pkg;
        try {
            pkg = readPackage(files);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "读取上传文件失败：" + e.getMessage());
        }

        ImportPreviewVO.FileSummary ps = emptySummary("players.csv");
        ImportPreviewVO.FileSummary ms = emptySummary("matches.csv");
        ImportPreviewVO.FileSummary mps = emptySummary("match_players.csv");
        vo.setPlayers(ps);
        vo.setMatches(ms);
        vo.setMatchPlayers(mps);

        Set<String> playerUids = new HashSet<>();
        Set<String> matchUids = new HashSet<>();

        PackageFile pf = pkg.files.get("players");
        if (pf == null) {
            errors.add("缺少文件：players.csv");
        } else {
            try {
                CsvTable table = parseCsv(pf.fileName, pf.bytes);
                validatePlayers(table, ps, playerUids);
            } catch (Exception e) {
                errors.add("players.csv 解析失败：" + e.getMessage());
            }
        }

        PackageFile mf = pkg.files.get("matches");
        if (mf == null) {
            errors.add("缺少文件：matches.csv");
        } else {
            try {
                CsvTable table = parseCsv(mf.fileName, mf.bytes);
                validateMatches(table, ms, matchUids);
            } catch (Exception e) {
                errors.add("matches.csv 解析失败：" + e.getMessage());
            }
        }

        PackageFile mpf = pkg.files.get("matchPlayers");
        if (mpf == null) {
            errors.add("缺少文件：match_players.csv");
        } else {
            try {
                CsvTable table = parseCsv(mpf.fileName, mpf.bytes);
                validateMatchPlayers(table, mps, playerUids, matchUids);
            } catch (Exception e) {
                errors.add("match_players.csv 解析失败：" + e.getMessage());
            }
        }

        boolean valid = errors.isEmpty()
                && ps.getMissingColumns().isEmpty() && ms.getMissingColumns().isEmpty()
                && mps.getMissingColumns().isEmpty()
                && ps.getInvalid() == 0 && ms.getInvalid() == 0 && mps.getInvalid() == 0;
        vo.setValid(valid);

        String status = valid ? "PREVIEWING" : "FAILED";
        ImportJob job = new ImportJob();
        job.setGameCode(game);
        job.setDatasetVersion(version);
        job.setFileName(pkg.names);
        job.setFileSize(pkg.totalBytes);
        job.setStatus(status);
        job.setCreatedBy(UserContext.userId());
        importJobMapper.insert(job);
        vo.setJobId(job.getId());
        try {
            String previewJson = objectMapper.writeValueAsString(vo);
            importJobMapper.updateResult(job.getId(), status, version, previewJson, null,
                    valid ? null : LocalDateTime.now());
        } catch (Exception e) {
            log.warn("导入预览记录序列化失败 jobId={}：{}", job.getId(), e.getMessage());
        }

        log.info("导入预览 jobId={} game={} version={} valid={} players={}/{} matches={}/{} matchPlayers={}/{}",
                job.getId(), game, version, valid,
                ps.getValid(), ps.getTotal(), ms.getValid(), ms.getTotal(),
                mps.getValid(), mps.getTotal());
        return vo;
    }

    private void validatePlayers(CsvTable table, ImportPreviewVO.FileSummary summary, Set<String> uids) {
        List<String> missing = missingColumns(table, "game_uid", "nickname", "region", "level", "mmr");
        if (!missing.isEmpty()) {
            summary.setMissingColumns(missing);
            summary.setTotal(table.rows.size());
            return;
        }
        summary.setTotal(table.rows.size());
        for (Row row : table.rows) {
            try {
                String uid = required(table, row, "game_uid", 40);
                String nickname = required(table, row, "nickname", 40);
                String region = required(table, row, "region", 20);
                int level = intField(table, row, "level");
                if (level < 1) {
                    throw new IllegalArgumentException("level 必须 >= 1");
                }
                BigDecimal mmr = decimalField(table, row, "mmr", BigDecimal.ZERO, true);
                if (mmr.signum() < 0) {
                    throw new IllegalArgumentException("mmr 不能为负");
                }
                optionalDecimal(table, row, "mmr_sigma", BigDecimal.valueOf(350), true);
                optionalInt(table, row, "matches_played", 0, true);
                optionalInt(table, row, "win_count", 0, true);
                optionalInt(table, row, "report_count_30d", 0, true);
                Integer status = optionalInt(table, row, "status", 1, false);
                if (status != 0 && status != 1) {
                    throw new IllegalArgumentException("status 只能是 0 或 1");
                }
                if (!uids.add(uid)) {
                    summary.setDuplicate(summary.getDuplicate() + 1);
                } else {
                    summary.setValid(summary.getValid() + 1);
                }
            } catch (Exception e) {
                summary.setInvalid(summary.getInvalid() + 1);
                addRowError(summary, row.lineNo, e.getMessage());
            }
        }
    }

    private void validateMatches(CsvTable table, ImportPreviewVO.FileSummary summary, Set<String> uids) {
        List<String> missing = missingColumns(table, "match_uid", "start_time", "duration_sec", "winning_team");
        if (!missing.isEmpty()) {
            summary.setMissingColumns(missing);
            summary.setTotal(table.rows.size());
            return;
        }
        summary.setTotal(table.rows.size());
        for (Row row : table.rows) {
            try {
                String uid = required(table, row, "match_uid", 40);
                String mode = trim(tableCol(table, row, "mode"));
                if (mode == null) {
                    mode = "RANKED";
                }
                if (mode.length() > 20) {
                    throw new IllegalArgumentException("mode 不超过 20 字符");
                }
                String timeStr = required(table, row, "start_time", 19).replace('T', ' ');
                LocalDateTime startTime;
                try {
                    startTime = LocalDateTime.parse(timeStr, DT);
                } catch (DateTimeParseException e) {
                    throw new IllegalArgumentException("start_time 需为 yyyy-MM-dd HH:mm:ss");
                }
                int duration = intField(table, row, "duration_sec");
                if (duration <= 0) {
                    throw new IllegalArgumentException("duration_sec 必须大于 0");
                }
                int winningTeam = intField(table, row, "winning_team");
                if (winningTeam != 1 && winningTeam != 2) {
                    throw new IllegalArgumentException("winning_team 只能是 1 或 2");
                }
                optionalDecimal(table, row, "avg_mmr", BigDecimal.ZERO, true);
                optionalDecimal(table, row, "mmr_gap", BigDecimal.ZERO, true);
                BigDecimal quality = optionalDecimal(table, row, "quality_score", BigDecimal.ZERO, true);
                if (quality.compareTo(BigDecimal.ONE) > 0) {
                    throw new IllegalArgumentException("quality_score 需在 0~1 之间");
                }
                Integer anomaly = optionalInt(table, row, "anomaly_flag", 0, false);
                if (anomaly != 0 && anomaly != 1) {
                    throw new IllegalArgumentException("anomaly_flag 只能是 0 或 1");
                }
                if (!uids.add(uid)) {
                    summary.setDuplicate(summary.getDuplicate() + 1);
                } else {
                    summary.setValid(summary.getValid() + 1);
                }
            } catch (Exception e) {
                summary.setInvalid(summary.getInvalid() + 1);
                addRowError(summary, row.lineNo, e.getMessage());
            }
        }
    }

    private void validateMatchPlayers(CsvTable table, ImportPreviewVO.FileSummary summary,
                                      Set<String> playerUids, Set<String> matchUids) {
        List<String> missing = missingColumns(table, "match_uid", "game_uid", "team", "result");
        if (!missing.isEmpty()) {
            summary.setMissingColumns(missing);
            summary.setTotal(table.rows.size());
            return;
        }
        summary.setTotal(table.rows.size());
        Set<String> pairKeys = new HashSet<>();
        for (Row row : table.rows) {
            try {
                String matchUid = required(table, row, "match_uid", 40);
                String gameUid = required(table, row, "game_uid", 40);
                if (!matchUids.contains(matchUid)) {
                    throw new IllegalArgumentException("match_uid 不存在于 matches.csv：" + matchUid);
                }
                if (!playerUids.contains(gameUid)) {
                    throw new IllegalArgumentException("game_uid 不存在于 players.csv：" + gameUid);
                }
                int team = intField(table, row, "team");
                if (team != 1 && team != 2) {
                    throw new IllegalArgumentException("team 只能是 1 或 2");
                }
                int result = intField(table, row, "result");
                if (result != 0 && result != 1) {
                    throw new IllegalArgumentException("result 只能是 0 或 1");
                }
                String role = trim(tableCol(table, row, "role_name"));
                if (role != null && role.length() > 20) {
                    throw new IllegalArgumentException("role_name 不超过 20 字符");
                }
                optionalInt(table, row, "hero_id", 0, false);
                optionalInt(table, row, "kills", 0, true);
                optionalInt(table, row, "deaths", 0, true);
                optionalInt(table, row, "assists", 0, true);
                optionalDecimal(table, row, "accuracy", BigDecimal.ZERO, true);
                optionalInt(table, row, "apm", 0, true);
                optionalInt(table, row, "damage", 0, true);
                optionalInt(table, row, "gold", 0, true);
                optionalInt(table, row, "event_count", 0, true);
                if (!pairKeys.add(matchUid + "\u0000" + gameUid)) {
                    summary.setDuplicate(summary.getDuplicate() + 1);
                } else {
                    summary.setValid(summary.getValid() + 1);
                }
            } catch (Exception e) {
                summary.setInvalid(summary.getInvalid() + 1);
                addRowError(summary, row.lineNo, e.getMessage());
            }
        }
    }

    // ---------------- CSV / ZIP 读取 ----------------

    private PackageData readPackage(List<MultipartFile> files) {
        PackageData data = new PackageData();
        for (MultipartFile f : files) {
            if (f == null || f.isEmpty()) {
                continue;
            }
            String original = f.getOriginalFilename() == null ? "upload.bin" : basename(f.getOriginalFilename());
            String lower = original.toLowerCase(Locale.ROOT);
            if (data.names.isEmpty()) {
                data.names = original;
            }
            if (lower.endsWith(".zip")) {
                if (f.getSize() > MAX_PACKAGE_BYTES) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "zip 包不能超过 30MB");
                }
                try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(f.getBytes()), StandardCharsets.UTF_8)) {
                    ZipEntry entry;
                    while ((entry = zis.getNextEntry()) != null) {
                        if (entry.isDirectory()) {
                            continue;
                        }
                        String name = basename(entry.getName());
                        String logical = logicalName(name);
                        if (logical == null) {
                            continue;
                        }
                        if (data.files.containsKey(logical)) {
                            throw new BusinessException(ErrorCode.BAD_REQUEST, "zip 内重复文件：" + name);
                        }
                        byte[] bytes = readLimited(zis, MAX_FILE_BYTES, name);
                        put(data, logical, name, bytes);
                    }
                } catch (IOException e) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "zip 读取失败：" + e.getMessage());
                }
            } else {
                String logical = logicalName(lower);
                if (logical == null) {
                    continue;
                }
                if (data.files.containsKey(logical)) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "重复上传文件：" + original);
                }
                try {
                    byte[] bytes = f.getBytes();
                    if (bytes.length > MAX_FILE_BYTES) {
                        throw new BusinessException(ErrorCode.BAD_REQUEST, original + " 不能超过 10MB");
                    }
                    put(data, logical, original, bytes);
                } catch (IOException e) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "读取 " + original + " 失败：" + e.getMessage());
                }
            }
        }
        if (data.files.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "未找到 players.csv / matches.csv / match_players.csv，或 zip 内不包含这些文件");
        }
        if (data.totalBytes > MAX_PACKAGE_BYTES) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "导入包总大小不能超过 30MB");
        }
        return data;
    }

    private void put(PackageData data, String logical, String name, byte[] bytes) {
        if (data.totalBytes + bytes.length > MAX_PACKAGE_BYTES) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "导入包总大小不能超过 30MB");
        }
        data.files.put(logical, new PackageFile(name, bytes));
        data.totalBytes += bytes.length;
    }

    private byte[] readLimited(InputStream in, long max, String name) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        long total = 0;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > max) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, name + " 解压后不能超过 10MB");
            }
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private String logicalName(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if ("players.csv".equals(n) || "players".equals(n)) {
            return "players";
        }
        if ("matches.csv".equals(n) || "matches".equals(n)) {
            return "matches";
        }
        if ("match_players.csv".equals(n) || "matchplayers.csv".equals(n)
                || "match-players.csv".equals(n) || "match_players".equals(n)) {
            return "matchPlayers";
        }
        return null;
    }

    private String basename(String path) {
        if (path == null) {
            return "upload.bin";
        }
        String p = path.replace('\\', '/');
        int i = p.lastIndexOf('/');
        return i >= 0 ? p.substring(i + 1) : p;
    }

    private CsvTable parseCsv(String fileName, byte[] bytes) {
        List<Row> rows = new ArrayList<>();
        List<String> headers;
        Map<String, Integer> idx = new HashMap<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (headerLine == null || headerLine.trim().isEmpty()) {
                throw new IllegalArgumentException(fileName + " 没有表头");
            }
            if (headerLine.startsWith("\uFEFF")) {
                headerLine = headerLine.substring(1);
            }
            headers = splitCsvLine(headerLine);
            for (int i = 0; i < headers.size(); i++) {
                String h = headers.get(i).trim();
                if (h.isEmpty()) {
                    continue;
                }
                if (idx.containsKey(h)) {
                    throw new IllegalArgumentException(fileName + " 表头重复：" + h);
                }
                idx.put(h, i);
            }
            String line;
            int lineNo = 1;
            while ((line = reader.readLine()) != null) {
                lineNo++;
                if (line.trim().isEmpty()) {
                    continue;
                }
                if (rows.size() >= MAX_ROWS_PER_FILE) {
                    throw new IllegalArgumentException(fileName + " 超过单文件 " + MAX_ROWS_PER_FILE + " 行上限");
                }
                rows.add(new Row(lineNo, splitCsvLine(line)));
            }
        } catch (IOException e) {
            throw new IllegalArgumentException(fileName + " 读取失败：" + e.getMessage());
        }
        if (idx.isEmpty()) {
            throw new IllegalArgumentException(fileName + " 没有有效表头列");
        }
        CsvTable t = new CsvTable();
        t.headers = headers;
        t.idx = idx;
        t.rows = rows;
        return t;
    }

    private List<String> missingColumns(CsvTable table, String... required) {
        List<String> missing = new ArrayList<>();
        for (String c : required) {
            if (!table.idx.containsKey(c)) {
                missing.add(c);
            }
        }
        return missing;
    }

    private String tableCol(CsvTable table, Row row, String name) {
        Integer i = table.idx.get(name);
        if (i == null || i < 0 || i >= row.cols.size()) {
            return "";
        }
        String v = row.cols.get(i);
        return v == null ? "" : v.trim();
    }

    private String required(CsvTable table, Row row, String name, int maxLen) {
        String v = tableCol(table, row, name);
        if (v.isEmpty()) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        if (v.length() > maxLen) {
            throw new IllegalArgumentException(name + " 超过 " + maxLen + " 字符");
        }
        return v;
    }

    private int intField(CsvTable table, Row row, String name) {
        String v = tableCol(table, row, name);
        if (v.isEmpty()) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        try {
            return Integer.parseInt(v);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(name + " 不是合法整数");
        }
    }

    private BigDecimal decimalField(CsvTable table, Row row, String name, BigDecimal def, boolean nonNegative) {
        String v = tableCol(table, row, name);
        if (v.isEmpty()) {
            if (def == null) {
                throw new IllegalArgumentException(name + " 不能为空");
            }
            return def;
        }
        try {
            BigDecimal d = new BigDecimal(v);
            if (nonNegative && d.signum() < 0) {
                throw new IllegalArgumentException(name + " 不能为负");
            }
            return d;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(name + " 不是合法数字");
        }
    }

    private Integer optionalInt(CsvTable table, Row row, String name, int def, boolean nonNegative) {
        String v = tableCol(table, row, name);
        if (v.isEmpty()) {
            return def;
        }
        try {
            int x = Integer.parseInt(v);
            if (nonNegative && x < 0) {
                throw new IllegalArgumentException(name + " 不能为负");
            }
            return x;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(name + " 不是合法整数");
        }
    }

    private BigDecimal optionalDecimal(CsvTable table, Row row, String name, BigDecimal def, boolean nonNegative) {
        return decimalField(table, row, name, def, nonNegative);
    }

    private void addRowError(ImportPreviewVO.FileSummary summary, int lineNo, String msg) {
        if (summary.getRowErrors().size() < 10) {
            summary.getRowErrors().add("第 " + lineNo + " 行：" + msg);
        }
    }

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

    private ImportPreviewVO.FileSummary emptySummary(String fileName) {
        ImportPreviewVO.FileSummary s = new ImportPreviewVO.FileSummary();
        s.setFileName(fileName);
        return s;
    }

    private String normalizeGame(String gameCode) {
        String g = gameCode == null ? "LOL" : gameCode.trim().toUpperCase(Locale.ROOT);
        if (g.isEmpty()) {
            g = "LOL";
        }
        if (!SUPPORTED_GAMES.contains(g)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "暂不支持的游戏编码：" + gameCode + "（当前支持 LOL/GENERIC）");
        }
        return g;
    }

    private String generateVersion(String game) {
        String base = game.toLowerCase(Locale.ROOT) + "-" + LocalDateTime.now().format(VER_TS);
        String v = base;
        int i = 1;
        while (datasetMapper.countByVersion(v) > 0 && i < 20) {
            v = base + "-" + i;
            i++;
        }
        return v;
    }

    private String trim(String v) {
        if (v == null) {
            return null;
        }
        String s = v.trim();
        return s.isEmpty() ? null : s;
    }

    // ---------------- 内部结构 ----------------

    private static class PackageData {
        Map<String, PackageFile> files = new LinkedHashMap<>();
        long totalBytes = 0;
        String names = "";
    }

    private static class PackageFile {
        final String fileName;
        final byte[] bytes;

        PackageFile(String fileName, byte[] bytes) {
            this.fileName = fileName;
            this.bytes = bytes;
        }
    }

    private static class CsvTable {
        List<String> headers;
        Map<String, Integer> idx;
        List<Row> rows;
    }

    private static class Row {
        final int lineNo;
        final List<String> cols;

        Row(int lineNo, List<String> cols) {
            this.lineNo = lineNo;
            this.cols = cols;
        }
    }
}
