package com.arenaops.service.impl;

import com.arenaops.common.BusinessException;
import com.arenaops.common.ErrorCode;
import com.arenaops.common.PageResult;
import com.arenaops.common.UserContext;
import com.arenaops.entity.Dataset;
import com.arenaops.entity.GameMatch;
import com.arenaops.entity.ImportJob;
import com.arenaops.entity.MatchPlayer;
import com.arenaops.entity.Player;
import com.arenaops.game.lol.LolDataMapper;
import com.arenaops.mapper.DatasetMapper;
import com.arenaops.mapper.GameMatchMapper;
import com.arenaops.mapper.ImportJobMapper;
import com.arenaops.mapper.MatchPlayerMapper;
import com.arenaops.mapper.PlayerMapper;
import com.arenaops.service.ImportService;
import com.arenaops.vo.ImportPreviewVO;
import com.arenaops.vo.ImportResultVO;
import com.arenaops.vo.ImportTemplateVO;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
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
import java.util.concurrent.ThreadLocalRandom;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 管理员统一 CSV 包：模板 + 预览/校验 + 正式导入（3c）。
 * 预览只写 import_job；正式导入在同一事务内写 player / game_match / match_player / dataset。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ImportServiceImpl implements ImportService {

    private final DatasetMapper datasetMapper;
    private final ImportJobMapper importJobMapper;
    private final PlayerMapper playerMapper;
    private final GameMatchMapper gameMatchMapper;
    private final MatchPlayerMapper matchPlayerMapper;
    private final PlatformTransactionManager txManager;
    private final ObjectMapper objectMapper;

    private static final Set<String> SUPPORTED_GAMES =
            new HashSet<>(Arrays.asList("LOL", "GENERIC"));
    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final int MAX_ROWS_PER_FILE = 250000;
    private static final long MAX_FILE_BYTES = 20L * 1024 * 1024;
    private static final long MAX_PACKAGE_BYTES = 50L * 1024 * 1024;
    /** 与 player/game_match 等业务表的 dataset_version VARCHAR(16) 保持一致 */
    private static final int MAX_VERSION_LENGTH = 16;
    private static final int BATCH_SIZE = 500;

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
        List<String> versionErrors = new ArrayList<>();
        String version = trim(datasetVersion);
        if (version == null) {
            version = generateVersion(game);
        } else if (version.length() > MAX_VERSION_LENGTH) {
            versionErrors.add("datasetVersion 不能超过 " + MAX_VERSION_LENGTH + " 字符");
        } else if (datasetMapper.countByVersion(version) > 0) {
            versionErrors.add("数据集版本已存在：" + version);
        }

        PackageData pkg;
        try {
            pkg = readPackage(files);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "读取上传文件失败：" + e.getMessage());
        }

        Validation v = validatePackage(game, version, pkg, versionErrors);
        ImportPreviewVO vo = v.preview;
        boolean valid = vo.isValid();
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
            String previewJson = toJson(vo);
            importJobMapper.updateResult(job.getId(), status, version, previewJson, null,
                    valid ? null : LocalDateTime.now());
        } catch (Exception e) {
            log.warn("导入预览记录序列化失败 jobId={}：{}", job.getId(), e.getMessage());
        }

        log.info("导入预览 jobId={} game={} version={} valid={} players={}/{} matches={}/{} matchPlayers={}/{}",
                job.getId(), game, version, valid,
                vo.getPlayers().getValid(), vo.getPlayers().getTotal(),
                vo.getMatches().getValid(), vo.getMatches().getTotal(),
                vo.getMatchPlayers().getValid(), vo.getMatchPlayers().getTotal());
        return vo;
    }

    @Override
    public PageResult<ImportJob> jobs(String gameCode, String status, int page, int size) {
        int p = Math.max(page, 1);
        int s = Math.max(1, Math.min(size, 100));
        String g = trim(gameCode);
        String st = trim(status);
        PageHelper.startPage(p, s);
        List<ImportJob> list = importJobMapper.page(
                g == null ? null : g.toUpperCase(Locale.ROOT),
                st == null ? null : st.toUpperCase(Locale.ROOT));
        PageInfo<ImportJob> info = new PageInfo<>(list);
        return PageResult.of(info.getList(), info.getTotal(), p, s);
    }

    @Override
    public ImportResultVO importPackage(String gameCode, String datasetVersion, Long jobId,
                                        List<MultipartFile> files) {
        String game = normalizeGame(gameCode);
        if (files == null || files.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请上传 players.csv / matches.csv / match_players.csv 或 zip 包");
        }
        ImportJob existingJob = null;
        if (jobId != null) {
            existingJob = importJobMapper.findById(jobId);
            if (existingJob == null) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "导入任务不存在：" + jobId);
            }
            if (!game.equalsIgnoreCase(existingJob.getGameCode())) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "导入任务所属游戏为 " + existingJob.getGameCode() + "，与请求的 " + game + " 不一致");
            }
        }

        PackageData pkg;
        try {
            pkg = readPackage(files);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "读取上传文件失败：" + e.getMessage());
        }

        String version;
        try {
            version = resolveVersionForImport(game, datasetVersion, existingJob);
        } catch (BusinessException e) {
            recordValidationFailure(existingJob, game, safeVersion(datasetVersion, existingJob),
                    pkg, null, e.getMessage());
            throw e;
        }

        Validation v = validatePackage(game, version, pkg, new ArrayList<>());
        String previewJson = toJson(v.preview);
        if (!v.preview.isValid()) {
            String msg = validationMessage(v.preview);
            recordValidationFailure(existingJob, game, version, pkg, previewJson, msg);
            throw new BusinessException(ErrorCode.BAD_REQUEST, msg);
        }

        ImportJob job = existingJob;
        if (job == null) {
            job = new ImportJob();
            job.setGameCode(game);
            job.setDatasetVersion(version);
            job.setFileName(pkg.names);
            job.setFileSize(pkg.totalBytes);
            job.setStatus("IMPORTING");
            job.setPreviewJson(previewJson);
            job.setCreatedBy(UserContext.userId());
            importJobMapper.insert(job);
        } else {
            importJobMapper.updateResult(job.getId(), "IMPORTING", version, previewJson, null, null);
        }

        final Long finalJobId = job.getId();
        try {
            TransactionTemplate template = new TransactionTemplate(txManager);
            return template.execute(status -> doImport(game, version, v, pkg, finalJobId));
        } catch (DuplicateKeyException e) {
            boolean versionConflict = datasetMapper.countByVersion(version) > 0;
            String msg = versionConflict ? "数据集版本已存在：" + version
                    : "导入失败：唯一键冲突（玩家/对局/参赛者已存在）";
            markJobFailed(finalJobId, version, previewJson, msg);
            throw new BusinessException(versionConflict ? ErrorCode.CONFLICT : ErrorCode.INTERNAL, msg);
        } catch (BusinessException e) {
            markJobFailed(finalJobId, version, previewJson, e.getMessage());
            throw e;
        } catch (RuntimeException e) {
            log.error("正式导入失败 jobId={} game={} version={}", finalJobId, game, version, e);
            String msg = "导入失败，已回滚：" + rootMessage(e);
            markJobFailed(finalJobId, version, previewJson, msg);
            throw new BusinessException(ErrorCode.INTERNAL, msg);
        }
    }

    private String resolveVersionForImport(String game, String datasetVersion, ImportJob existingJob) {
        String v = trim(datasetVersion);
        if (v == null && existingJob != null) {
            v = trim(existingJob.getDatasetVersion());
        }
        if (v == null) {
            return generateVersion(game);
        }
        if (v.length() > MAX_VERSION_LENGTH) {
            throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "datasetVersion 不能超过 " + MAX_VERSION_LENGTH + " 字符");
        }
        if (datasetMapper.countByVersion(v) > 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "数据集版本已存在：" + v);
        }
        return v;
    }

    private String safeVersion(String requested, ImportJob existingJob) {
        String v = trim(requested);
        if (v == null && existingJob != null) {
            v = trim(existingJob.getDatasetVersion());
        }
        if (v == null) {
            return null;
        }
        return v.length() > 32 ? v.substring(0, 32) : v;
    }

    private void recordValidationFailure(ImportJob existingJob, String game, String version,
                                         PackageData pkg, String previewJson, String message) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", false);
        result.put("message", message);
        String resultJson = toJson(result);
        String pj = previewJson != null ? previewJson
                : (existingJob != null ? existingJob.getPreviewJson() : null);
        LocalDateTime now = LocalDateTime.now();
        try {
            if (existingJob != null) {
                importJobMapper.updateResult(existingJob.getId(), "FAILED", version, pj, resultJson, now);
            } else {
                ImportJob job = new ImportJob();
                job.setGameCode(game);
                job.setDatasetVersion(version);
                job.setFileName(pkg.names);
                job.setFileSize(pkg.totalBytes);
                job.setStatus("FAILED");
                job.setPreviewJson(pj);
                job.setResultJson(resultJson);
                job.setCreatedBy(UserContext.userId());
                importJobMapper.insert(job);
                importJobMapper.updateResult(job.getId(), "FAILED", version, pj, resultJson, now);
            }
        } catch (Exception e) {
            log.warn("记录导入失败任务失败 game={} version={}：{}", game, version, e.getMessage());
        }
    }

    private void markJobFailed(Long jobId, String version, String previewJson, String message) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", false);
        result.put("message", message);
        try {
            importJobMapper.updateResult(jobId, "FAILED", version, previewJson, toJson(result),
                    LocalDateTime.now());
        } catch (Exception e) {
            log.warn("更新导入失败任务失败 jobId={}：{}", jobId, e.getMessage());
        }
    }

    private String validationMessage(ImportPreviewVO vo) {
        List<String> all = new ArrayList<>(vo.getErrors());
        for (ImportPreviewVO.FileSummary fs : Arrays.asList(vo.getPlayers(), vo.getMatches(), vo.getMatchPlayers())) {
            if (fs == null) {
                continue;
            }
            if (!fs.getMissingColumns().isEmpty()) {
                all.add(fs.getFileName() + " 缺少列：" + String.join(",", fs.getMissingColumns()));
            }
            if (fs.getInvalid() > 0) {
                all.add(fs.getFileName() + " 有 " + fs.getInvalid() + " 行非法");
            }
        }
        if (all.isEmpty()) {
            return "导入校验未通过";
        }
        List<String> shown = all.size() > 3 ? all.subList(0, 3) : all;
        return "导入校验未通过：" + String.join("；", shown);
    }

    private ImportResultVO doImport(String game, String version, Validation v, PackageData pkg, Long jobId) {
        ImportPreviewVO preview = v.preview;
        boolean raw = LolDataMapper.RAW_MATCH.equals(preview.getFormat());
        String sourceType = raw ? "REAL_EXTERNAL" : "IMPORTED";

        // ---- player ----
        Set<String> playerUidSet = new HashSet<>();
        for (Player p : v.players) {
            playerUidSet.add(p.getGameUid());
        }
        Set<String> existingPlayers = findExistingPlayers(playerUidSet);
        List<Player> freshPlayers = new ArrayList<>();
        for (Player p : v.players) {
            if (existingPlayers.contains(p.getGameUid())) {
                continue;
            }
            p.setDatasetVersion(version);
            freshPlayers.add(p);
        }
        int playerInserted = 0;
        for (List<Player> chunk : chunks(freshPlayers)) {
            playerInserted += playerMapper.insertBatch(chunk);
        }
        int playerSkipped = v.players.size() - playerInserted + v.playersDup;

        // ---- game_match ----
        Set<String> matchUidSet = new HashSet<>();
        for (GameMatch m : v.matches) {
            matchUidSet.add(m.getMatchUid());
        }
        Set<String> existingMatches = findExistingMatches(matchUidSet);
        List<GameMatch> freshMatches = new ArrayList<>();
        for (GameMatch m : v.matches) {
            if (existingMatches.contains(m.getMatchUid())) {
                continue;
            }
            m.setDatasetVersion(version);
            freshMatches.add(m);
        }
        int matchInserted = 0;
        for (List<GameMatch> chunk : chunks(freshMatches)) {
            matchInserted += gameMatchMapper.insertBatch(chunk);
        }
        int matchSkipped = v.matches.size() - matchInserted + v.matchesDup;

        // ---- match_player ----
        Set<String> needPlayerUids = new HashSet<>();
        Set<String> needMatchUids = new HashSet<>();
        for (MatchPlayerRow r : v.matchPlayers) {
            needPlayerUids.add(r.gameUid);
            needMatchUids.add(r.matchUid);
        }
        Map<String, Long> playerIds = loadPlayerIds(needPlayerUids);
        Map<String, Long> matchIds = loadMatchIds(needMatchUids);
        List<MatchPlayer> mps = new ArrayList<>();
        for (MatchPlayerRow r : v.matchPlayers) {
            Long pid = playerIds.get(r.gameUid);
            Long mid = matchIds.get(r.matchUid);
            if (pid == null || mid == null) {
                throw new BusinessException(ErrorCode.BAD_REQUEST,
                        "match_players 引用不存在：match_uid=" + r.matchUid + ", game_uid=" + r.gameUid);
            }
            r.matchPlayer.setMatchId(mid);
            r.matchPlayer.setPlayerId(pid);
            mps.add(r.matchPlayer);
        }
        int mpInserted = 0;
        for (List<MatchPlayer> chunk : chunks(mps)) {
            mpInserted += matchPlayerMapper.insertIgnoreBatch(chunk);
        }
        int mpSkipped = mps.size() - mpInserted + v.matchPlayersDup;

        // ---- dataset ----
        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("datasetVersion", version);
        manifest.put("gameCode", game);
        manifest.put("sourceType", sourceType);
        manifest.put("format", preview.getFormat());
        manifest.put("kind", raw ? LolDataMapper.RAW_MATCH : "UNIFIED_CSV");
        manifest.put("jobId", jobId);
        manifest.put("importedBy", UserContext.userId());
        manifest.put("importedAt", LocalDateTime.now().format(DT));
        manifest.put("files", fileManifests(pkg));
        manifest.put("summary", preview);
        Dataset ds = new Dataset();
        ds.setDatasetVersion(version);
        ds.setGameCode(game);
        ds.setName(truncate(raw ? "LOL_RAW_MATCH " + version : game + " 导入数据集 " + version, 100));
        ds.setSourceType(sourceType);
        ds.setSourceUri(truncate(pkg.names, 500));
        ds.setManifestJson(toJson(manifest));
        ds.setStatus("ACTIVE");
        ds.setCreatedBy(UserContext.userId());
        datasetMapper.insert(ds);

        int playerTotal = preview.getPlayers().getTotal();
        int matchTotal = preview.getMatches().getTotal();
        int mpTotal = preview.getMatchPlayers().getTotal();
        ImportResultVO res = new ImportResultVO();
        res.setJobId(jobId);
        res.setGameCode(game);
        res.setDatasetVersion(version);
        res.setFormat(preview.getFormat());
        res.setSuccess(true);
        res.setPlayers(fileResult("players.csv", playerTotal, playerInserted, playerSkipped,
                preview.getPlayers().getInvalid()));
        res.setMatches(fileResult("matches.csv", matchTotal, matchInserted, matchSkipped,
                preview.getMatches().getInvalid()));
        res.setMatchPlayers(fileResult("match_players.csv", mpTotal, mpInserted, mpSkipped,
                preview.getMatchPlayers().getInvalid()));

        String previewJson = toJson(preview);
        String resultJson = toJson(res);
        importJobMapper.updateResult(jobId, "SUCCESS", version, previewJson, resultJson, LocalDateTime.now());
        log.info("正式导入成功 jobId={} game={} version={} players={}/{} matches={}/{} matchPlayers={}/{}",
                jobId, game, version, playerInserted, playerTotal, matchInserted, matchTotal, mpInserted, mpTotal);
        return res;
    }

    private ImportResultVO.FileResult fileResult(String fileName, int total, int inserted,
                                                 int skipped, int invalid) {
        ImportResultVO.FileResult r = new ImportResultVO.FileResult();
        r.setFileName(fileName);
        r.setTotal(total);
        r.setInserted(inserted);
        r.setSkipped(skipped);
        r.setInvalid(invalid);
        return r;
    }

    private List<Map<String, Object>> fileManifests(PackageData pkg) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map.Entry<String, PackageFile> e : pkg.files.entrySet()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("logicalName", e.getKey());
            m.put("fileName", e.getValue().fileName);
            m.put("size", e.getValue().bytes.length);
            m.put("sha1", sha1Hex(e.getValue().bytes));
            list.add(m);
        }
        return list;
    }

    private String sha1Hex(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] digest = md.digest(bytes);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA1 计算失败", e);
        }
    }

    private Set<String> findExistingPlayers(Set<String> uids) {
        Set<String> existing = new HashSet<>();
        List<String> list = new ArrayList<>(uids);
        for (int i = 0; i < list.size(); i += BATCH_SIZE) {
            List<String> chunk = list.subList(i, Math.min(i + BATCH_SIZE, list.size()));
            existing.addAll(playerMapper.findExistingGameUids(chunk));
        }
        return existing;
    }

    private Set<String> findExistingMatches(Set<String> uids) {
        Set<String> existing = new HashSet<>();
        List<String> list = new ArrayList<>(uids);
        for (int i = 0; i < list.size(); i += BATCH_SIZE) {
            List<String> chunk = list.subList(i, Math.min(i + BATCH_SIZE, list.size()));
            existing.addAll(gameMatchMapper.findExistingMatchUids(chunk));
        }
        return existing;
    }

    private Map<String, Long> loadPlayerIds(Set<String> uids) {
        Map<String, Long> map = new HashMap<>();
        List<String> list = new ArrayList<>(uids);
        for (int i = 0; i < list.size(); i += BATCH_SIZE) {
            List<String> chunk = list.subList(i, Math.min(i + BATCH_SIZE, list.size()));
            for (Player p : playerMapper.findByGameUids(chunk)) {
                map.put(p.getGameUid(), p.getId());
            }
        }
        return map;
    }

    private Map<String, Long> loadMatchIds(Set<String> uids) {
        Map<String, Long> map = new HashMap<>();
        List<String> list = new ArrayList<>(uids);
        for (int i = 0; i < list.size(); i += BATCH_SIZE) {
            List<String> chunk = list.subList(i, Math.min(i + BATCH_SIZE, list.size()));
            for (GameMatch m : gameMatchMapper.findByMatchUids(chunk)) {
                map.put(m.getMatchUid(), m.getId());
            }
        }
        return map;
    }

    private <T> List<List<T>> chunks(List<T> list) {
        List<List<T>> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i += BATCH_SIZE) {
            out.add(list.subList(i, Math.min(i + BATCH_SIZE, list.size())));
        }
        return out;
    }

    private String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("JSON 序列化失败：" + e.getMessage(), e);
        }
    }

    private String rootMessage(Throwable e) {
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String m = root.getMessage();
        if (m == null || m.trim().isEmpty()) {
            return "未知错误";
        }
        m = m.trim();
        return m.length() > 200 ? m.substring(0, 200) : m;
    }

    private Validation validatePackage(String game, String version, PackageData pkg,
                                       List<String> initialErrors) {
        if (isRawLolPackage(game, pkg)) {
            return validateRawLolPackage(game, version, pkg, initialErrors);
        }
        Validation v = new Validation();
        ImportPreviewVO vo = v.preview;
        vo.setGameCode(game);
        vo.setDatasetVersion(version);
        vo.setFormat(LolDataMapper.UNIFIED);
        vo.getErrors().addAll(initialErrors);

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
            vo.getErrors().add("缺少文件：players.csv");
        } else {
            try {
                CsvTable table = parseCsv(pf.fileName, pf.bytes);
                validatePlayers(table, ps, v.players, playerUids);
            } catch (Exception e) {
                vo.getErrors().add("players.csv 解析失败：" + e.getMessage());
            }
        }

        PackageFile mf = pkg.files.get("matches");
        if (mf == null) {
            vo.getErrors().add("缺少文件：matches.csv");
        } else {
            try {
                CsvTable table = parseCsv(mf.fileName, mf.bytes);
                validateMatches(table, ms, v.matches, matchUids);
            } catch (Exception e) {
                vo.getErrors().add("matches.csv 解析失败：" + e.getMessage());
            }
        }

        PackageFile mpf = pkg.files.get("matchPlayers");
        if (mpf == null) {
            vo.getErrors().add("缺少文件：match_players.csv");
        } else {
            try {
                CsvTable table = parseCsv(mpf.fileName, mpf.bytes);
                validateMatchPlayers(table, mps, playerUids, matchUids, v.matchPlayers);
            } catch (Exception e) {
                vo.getErrors().add("match_players.csv 解析失败：" + e.getMessage());
            }
        }

        v.playersDup = ps.getDuplicate();
        v.matchesDup = ms.getDuplicate();
        v.matchPlayersDup = mps.getDuplicate();
        boolean valid = vo.getErrors().isEmpty()
                && ps.getMissingColumns().isEmpty() && ms.getMissingColumns().isEmpty()
                && mps.getMissingColumns().isEmpty()
                && ps.getInvalid() == 0 && ms.getInvalid() == 0 && mps.getInvalid() == 0;
        vo.setValid(valid);
        return v;
    }

    private boolean isRawLolPackage(String game, PackageData pkg) {
        PackageFile mf = pkg.files.get("matches");
        if (mf == null) {
            return false;
        }
        return LolDataMapper.isRawMatchesHeader(readHeader(mf.bytes), game);
    }

    private List<String> readHeader(byte[] bytes) {
        List<String> out = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8))) {
            String line = reader.readLine();
            if (line == null || line.trim().isEmpty()) {
                return out;
            }
            if (line.startsWith("\uFEFF")) {
                line = line.substring(1);
            }
            for (String h : splitCsvLine(line)) {
                out.add(h.trim());
            }
        } catch (IOException e) {
            return out;
        }
        return out;
    }

    private Validation validateRawLolPackage(String game, String version, PackageData pkg,
                                             List<String> initialErrors) {
        Validation v = new Validation();
        ImportPreviewVO vo = v.preview;
        vo.setGameCode(game);
        vo.setDatasetVersion(version);
        vo.setFormat(LolDataMapper.RAW_MATCH);
        vo.getErrors().addAll(initialErrors);

        ImportPreviewVO.FileSummary ps = emptySummary("players.csv");
        ImportPreviewVO.FileSummary ms = emptySummary("matches.csv");
        ImportPreviewVO.FileSummary mps = emptySummary("match_players.csv");
        vo.setPlayers(ps);
        vo.setMatches(ms);
        vo.setMatchPlayers(mps);

        if (pkg.files.containsKey("players") || pkg.files.containsKey("matchPlayers")) {
            vo.getErrors().add("LOL_RAW_MATCH 仅支持 matches.csv 单表导入");
        }
        PackageFile mf = pkg.files.get("matches");
        if (mf == null) {
            vo.getErrors().add("缺少文件：matches.csv");
        } else {
            try {
                CsvTable table = parseCsv(mf.fileName, mf.bytes);
                validateRawLolMatches(table, ms, v.matches);
            } catch (Exception e) {
                vo.getErrors().add("matches.csv 解析失败：" + e.getMessage());
            }
        }

        v.matchesDup = ms.getDuplicate();
        boolean valid = vo.getErrors().isEmpty()
                && ms.getMissingColumns().isEmpty()
                && ms.getInvalid() == 0;
        vo.setValid(valid);
        return v;
    }

    private void validateRawLolMatches(CsvTable table, ImportPreviewVO.FileSummary summary,
                                       List<GameMatch> out) {
        List<String> missing = missingColumns(table, "gameid", "queueid", "duration", "creation");
        if (!missing.isEmpty()) {
            summary.setMissingColumns(missing);
            summary.setTotal(table.rows.size());
            return;
        }
        summary.setTotal(table.rows.size());
        Set<String> uids = new HashSet<>();
        for (Row row : table.rows) {
            try {
                String gameId = required(table, row, "gameid", 40);
                int queueId = intField(table, row, "queueid");
                int duration = intField(table, row, "duration");
                if (duration <= 0) {
                    throw new IllegalArgumentException("duration 必须大于 0");
                }
                long creation = longField(table, row, "creation");
                if (creation <= 0) {
                    throw new IllegalArgumentException("creation 必须为正毫秒时间戳");
                }
                GameMatch m;
                try {
                    m = LolDataMapper.rawMatch(gameId, queueId, duration, creation);
                } catch (Exception e) {
                    throw new IllegalArgumentException("creation 不是合法毫秒时间戳");
                }
                if (!uids.add(gameId)) {
                    summary.setDuplicate(summary.getDuplicate() + 1);
                } else {
                    summary.setValid(summary.getValid() + 1);
                    out.add(m);
                }
            } catch (Exception e) {
                summary.setInvalid(summary.getInvalid() + 1);
                addRowError(summary, row.lineNo, e.getMessage());
            }
        }
    }

    private void validatePlayers(CsvTable table, ImportPreviewVO.FileSummary summary,
                                 List<Player> out, Set<String> uids) {
        List<String> missing = missingColumns(table, "game_uid", "nickname", "region", "level", "mmr");
        if (!missing.isEmpty()) {
            summary.setMissingColumns(missing);
            summary.setTotal(table.rows.size());
            return;
        }
        summary.setTotal(table.rows.size());
        for (Row row : table.rows) {
            try {
                Player p = new Player();
                p.setGameUid(required(table, row, "game_uid", 40));
                p.setNickname(required(table, row, "nickname", 40));
                p.setRegion(required(table, row, "region", 20));
                int level = intField(table, row, "level");
                if (level < 1) {
                    throw new IllegalArgumentException("level 必须 >= 1");
                }
                p.setLevel(level);
                BigDecimal mmr = decimalField(table, row, "mmr", BigDecimal.ZERO, true);
                if (mmr.signum() < 0) {
                    throw new IllegalArgumentException("mmr 不能为负");
                }
                p.setMmr(mmr);
                p.setMmrSigma(optionalDecimal(table, row, "mmr_sigma", BigDecimal.valueOf(350), true));
                p.setMatchesPlayed(optionalInt(table, row, "matches_played", 0, true));
                p.setWinCount(optionalInt(table, row, "win_count", 0, true));
                p.setReportCount30d(optionalInt(table, row, "report_count_30d", 0, true));
                Integer status = optionalInt(table, row, "status", 1, false);
                if (status != 0 && status != 1) {
                    throw new IllegalArgumentException("status 只能是 0 或 1");
                }
                p.setStatus(status);
                if (!uids.add(p.getGameUid())) {
                    summary.setDuplicate(summary.getDuplicate() + 1);
                } else {
                    summary.setValid(summary.getValid() + 1);
                    out.add(p);
                }
            } catch (Exception e) {
                summary.setInvalid(summary.getInvalid() + 1);
                addRowError(summary, row.lineNo, e.getMessage());
            }
        }
    }

    private void validateMatches(CsvTable table, ImportPreviewVO.FileSummary summary,
                                 List<GameMatch> out, Set<String> uids) {
        List<String> missing = missingColumns(table, "match_uid", "start_time", "duration_sec", "winning_team");
        if (!missing.isEmpty()) {
            summary.setMissingColumns(missing);
            summary.setTotal(table.rows.size());
            return;
        }
        summary.setTotal(table.rows.size());
        for (Row row : table.rows) {
            try {
                GameMatch m = new GameMatch();
                m.setMatchUid(required(table, row, "match_uid", 40));
                String mode = trim(tableCol(table, row, "mode"));
                if (mode == null) {
                    mode = "RANKED";
                }
                if (mode.length() > 20) {
                    throw new IllegalArgumentException("mode 不超过 20 字符");
                }
                m.setMode(mode);
                String timeStr = required(table, row, "start_time", 19).replace('T', ' ');
                LocalDateTime startTime;
                try {
                    startTime = LocalDateTime.parse(timeStr, DT);
                } catch (DateTimeParseException e) {
                    throw new IllegalArgumentException("start_time 需为 yyyy-MM-dd HH:mm:ss");
                }
                m.setStartTime(startTime);
                int duration = intField(table, row, "duration_sec");
                if (duration <= 0) {
                    throw new IllegalArgumentException("duration_sec 必须大于 0");
                }
                m.setDurationSec(duration);
                int winningTeam = intField(table, row, "winning_team");
                if (winningTeam != 1 && winningTeam != 2) {
                    throw new IllegalArgumentException("winning_team 只能是 1 或 2");
                }
                m.setWinningTeam(winningTeam);
                m.setAvgMmr(optionalDecimal(table, row, "avg_mmr", BigDecimal.ZERO, true));
                m.setMmrGap(optionalDecimal(table, row, "mmr_gap", BigDecimal.ZERO, true));
                BigDecimal quality = optionalDecimal(table, row, "quality_score", BigDecimal.ZERO, true);
                if (quality.compareTo(BigDecimal.ONE) > 0) {
                    throw new IllegalArgumentException("quality_score 需在 0~1 之间");
                }
                m.setQualityScore(quality);
                Integer anomaly = optionalInt(table, row, "anomaly_flag", 0, false);
                if (anomaly != 0 && anomaly != 1) {
                    throw new IllegalArgumentException("anomaly_flag 只能是 0 或 1");
                }
                m.setAnomalyFlag(anomaly);
                if (!uids.add(m.getMatchUid())) {
                    summary.setDuplicate(summary.getDuplicate() + 1);
                } else {
                    summary.setValid(summary.getValid() + 1);
                    out.add(m);
                }
            } catch (Exception e) {
                summary.setInvalid(summary.getInvalid() + 1);
                addRowError(summary, row.lineNo, e.getMessage());
            }
        }
    }

    private void validateMatchPlayers(CsvTable table, ImportPreviewVO.FileSummary summary,
                                      Set<String> playerUids, Set<String> matchUids,
                                      List<MatchPlayerRow> out) {
        List<String> missing = missingColumns(table, "match_uid", "game_uid", "team", "result");
        if (!missing.isEmpty()) {
            summary.setMissingColumns(missing);
            summary.setTotal(table.rows.size());
            return;
        }
        summary.setTotal(table.rows.size());
        Set<String> pairKeys = new HashSet<>();
        Set<String> checkPlayers = new HashSet<>();
        Set<String> checkMatches = new HashSet<>();
        List<MatchPlayerRow> pending = new ArrayList<>();
        for (Row row : table.rows) {
            try {
                String matchUid = required(table, row, "match_uid", 40);
                String gameUid = required(table, row, "game_uid", 40);
                int team = intField(table, row, "team");
                if (team != 1 && team != 2) {
                    throw new IllegalArgumentException("team 只能是 1 或 2");
                }
                int result = intField(table, row, "result");
                if (result != 0 && result != 1) {
                    throw new IllegalArgumentException("result 只能是 0 或 1");
                }
                MatchPlayer mp = new MatchPlayer();
                mp.setTeam(team);
                mp.setResult(result);
                String role = trim(tableCol(table, row, "role_name"));
                if (role != null && role.length() > 20) {
                    throw new IllegalArgumentException("role_name 不超过 20 字符");
                }
                mp.setRoleName(role);
                mp.setHeroId(optionalInt(table, row, "hero_id", 0, false));
                mp.setKills(optionalInt(table, row, "kills", 0, true));
                mp.setDeaths(optionalInt(table, row, "deaths", 0, true));
                mp.setAssists(optionalInt(table, row, "assists", 0, true));
                mp.setAccuracy(optionalDecimal(table, row, "accuracy", BigDecimal.ZERO, true));
                mp.setApm(optionalInt(table, row, "apm", 0, true));
                mp.setDamage(optionalInt(table, row, "damage", 0, true));
                mp.setGold(optionalInt(table, row, "gold", 0, true));
                mp.setEventCount(optionalInt(table, row, "event_count", 0, true));
                if (!matchUids.contains(matchUid)) {
                    checkMatches.add(matchUid);
                }
                if (!playerUids.contains(gameUid)) {
                    checkPlayers.add(gameUid);
                }
                pending.add(new MatchPlayerRow(row.lineNo, matchUid, gameUid, mp));
            } catch (Exception e) {
                summary.setInvalid(summary.getInvalid() + 1);
                addRowError(summary, row.lineNo, e.getMessage());
            }
        }
        Set<String> dbPlayers = findExistingPlayers(checkPlayers);
        Set<String> dbMatches = findExistingMatches(checkMatches);
        for (MatchPlayerRow pr : pending) {
            if (!matchUids.contains(pr.matchUid) && !dbMatches.contains(pr.matchUid)) {
                summary.setInvalid(summary.getInvalid() + 1);
                addRowError(summary, pr.lineNo, "match_uid 不存在于 matches.csv 或数据库：" + pr.matchUid);
                continue;
            }
            if (!playerUids.contains(pr.gameUid) && !dbPlayers.contains(pr.gameUid)) {
                summary.setInvalid(summary.getInvalid() + 1);
                addRowError(summary, pr.lineNo, "game_uid 不存在于 players.csv 或数据库：" + pr.gameUid);
                continue;
            }
            if (!pairKeys.add(pr.matchUid + "\u0000" + pr.gameUid)) {
                summary.setDuplicate(summary.getDuplicate() + 1);
            } else {
                summary.setValid(summary.getValid() + 1);
                out.add(pr);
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
            } else {
                data.names = data.names + "," + original;
            }
            if (lower.endsWith(".zip")) {
                if (f.getSize() > MAX_PACKAGE_BYTES) {
                    throw new BusinessException(ErrorCode.BAD_REQUEST, "zip 包不能超过 50MB");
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
                        throw new BusinessException(ErrorCode.BAD_REQUEST, original + " 不能超过 20MB");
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
            throw new BusinessException(ErrorCode.BAD_REQUEST, "导入包总大小不能超过 50MB");
        }
        return data;
    }

    private void put(PackageData data, String logical, String name, byte[] bytes) {
        if (data.totalBytes + bytes.length > MAX_PACKAGE_BYTES) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "导入包总大小不能超过 50MB");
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
                throw new BusinessException(ErrorCode.BAD_REQUEST, name + " 解压后不能超过 20MB");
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

    private long longField(CsvTable table, Row row, String name) {
        String v = tableCol(table, row, name);
        if (v.isEmpty()) {
            throw new IllegalArgumentException(name + " 不能为空");
        }
        try {
            return Long.parseLong(v);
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
        String prefix = "LOL".equals(game) ? "lol" : "gen";
        String date = LocalDateTime.now().format(DATE);
        for (int i = 0; i < 50; i++) {
            int n = ThreadLocalRandom.current().nextInt(36 * 36 * 36);
            String suffix = String.format("%3s", Long.toString(n, 36)).replace(' ', '0');
            String v = prefix + "-" + date + "-" + suffix;
            if (v.length() <= MAX_VERSION_LENGTH && datasetMapper.countByVersion(v) == 0) {
                return v;
            }
        }
        throw new BusinessException(ErrorCode.CONFLICT, "无法生成唯一的数据集版本，请手动指定 datasetVersion");
    }

    private String trim(String v) {
        if (v == null) {
            return null;
        }
        String s = v.trim();
        return s.isEmpty() ? null : s;
    }

    // ---------------- 内部结构 ----------------

    private static class Validation {
        final ImportPreviewVO preview = new ImportPreviewVO();
        final List<Player> players = new ArrayList<>();
        final List<GameMatch> matches = new ArrayList<>();
        final List<MatchPlayerRow> matchPlayers = new ArrayList<>();
        int playersDup;
        int matchesDup;
        int matchPlayersDup;
    }

    private static class MatchPlayerRow {
        final int lineNo;
        final String matchUid;
        final String gameUid;
        final MatchPlayer matchPlayer;

        MatchPlayerRow(int lineNo, String matchUid, String gameUid, MatchPlayer matchPlayer) {
            this.lineNo = lineNo;
            this.matchUid = matchUid;
            this.gameUid = gameUid;
            this.matchPlayer = matchPlayer;
        }
    }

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
