package com.arenaops.service.impl;

import com.arenaops.algo.lol.LolRoleBalancer;
import com.arenaops.algo.matching.EloModel;
import com.arenaops.algo.risk.LogisticModel;
import com.arenaops.algo.risk.RiskFeatures;
import com.arenaops.algo.risk.ScoreRule;
import com.arenaops.algo.matching.EloNearestMatcher;
import com.arenaops.algo.matching.GlickoModel;
import com.arenaops.algo.matching.MatchSimulator;
import com.arenaops.algo.matching.Matcher;
import com.arenaops.algo.matching.RandomMatcher;
import com.arenaops.algo.matching.Rating;
import com.arenaops.algo.matching.RatingModel;
import com.arenaops.algo.matching.SimPlayer;
import com.arenaops.algo.matching.SimulationResult;
import com.arenaops.algo.matching.TeamDivider;
import com.arenaops.algo.matching.TeamSplitter;
import com.arenaops.algo.matching.TrueSkillMatcher;
import com.arenaops.algo.matching.TrueSkillModel;
import com.arenaops.common.BusinessException;
import com.arenaops.common.ErrorCode;
import com.arenaops.common.UserContext;
import com.arenaops.dto.MatchExperimentDTO;
import com.arenaops.dto.RiskDataset;
import com.arenaops.entity.MatchExperiment;
import com.arenaops.entity.MatchExperimentMetric;
import com.arenaops.entity.Player;
import com.arenaops.entity.RiskTask;
import com.arenaops.game.MethodRegistry;
import com.arenaops.mapper.MatchExperimentMapper;
import com.arenaops.mapper.MatchPlayerMapper;
import com.arenaops.mapper.PlayerMapper;
import com.arenaops.mapper.RiskTaskMapper;
import com.arenaops.service.ExperimentService;
import com.arenaops.service.RiskFeatureLoader;
import com.arenaops.service.RiskModelSupport;
import com.arenaops.vo.ExperimentVO;
import com.arenaops.vo.RiskRecalibrateVO;
import com.arenaops.vo.RiskStatsVO;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 匹配实验服务（E1）
 * 幂等键：(datasetVersion, algorithm, teamSplit, paramsHash)
 * 数据集变化时旧实验会被标记为 STALE，避免新旧数据混着比。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ExperimentServiceImpl implements ExperimentService {

    private static final List<String> ALGOS = List.of("RANDOM", "ELO", "GLICKO", "TRUESKILL", "HYBRID");

    private final PlayerMapper playerMapper;
    private final MatchExperimentMapper experimentMapper;
    private final RiskFeatureLoader riskFeatureLoader;
    private final RiskModelSupport riskModelSupport;
    private final RiskTaskMapper riskTaskMapper;
    private final MatchPlayerMapper matchPlayerMapper;
    private final MethodRegistry methodRegistry;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public List<ExperimentVO> runMatchExperiment(MatchExperimentDTO dto) {
        List<String> combos = (dto.getCombos() != null && !dto.getCombos().isEmpty())
                ? dto.getCombos()
                : List.of(dto.getAlgorithm() + ":" + dto.getTeamSplit());

        List<ExperimentVO> results = new ArrayList<>();
        for (String combo : combos) {
            String[] parts = combo.split(":");
            if (parts.length != 2) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "组合格式错误，应为 算法:分队，如 ELO:SNAKE");
            }
            results.add(runOne(parts[0].trim().toUpperCase(), parts[1].trim().toUpperCase(), dto));
        }
        return results;
    }

    private ExperimentVO runOne(String algorithm, String teamSplit, MatchExperimentDTO dto) {
        if (!ALGOS.contains(algorithm)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的算法：" + algorithm);
        }
        if (!List.of("SNAKE", "ENUM_OPT", "LOL_ROLE_BALANCE").contains(teamSplit)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的分队策略：" + teamSplit);
        }
        // 显式传 datasetVersion 时先做跨游戏校验（专属方法只允许对应游戏数据集）
        if (dto.getDatasetVersion() != null && !dto.getDatasetVersion().trim().isEmpty()) {
            methodRegistry.assertMethodAllowed(algorithm, dto.getDatasetVersion().trim());
            methodRegistry.assertMethodAllowed(teamSplit, dto.getDatasetVersion().trim());
        }

        // 1) 数据集与玩家
        List<Player> players = playerMapper.findAllForSimulation(dto.getDatasetVersion());
        if (players.isEmpty()) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "没有可用玩家数据，请先导入数据集");
        }
        String datasetVersion = dto.getDatasetVersion() != null && !dto.getDatasetVersion().isEmpty()
                ? dto.getDatasetVersion()
                : players.get(0).getDatasetVersion();

        // 通用方法不限数据集；GAME_SPECIFIC 方法要求数据集 gameCode 与方法 gameCode 一致
        methodRegistry.assertMethodAllowed(algorithm, datasetVersion);
        methodRegistry.assertMethodAllowed(teamSplit, datasetVersion);

        List<Map<String, Object>> truths = playerMapper.findGroundTruth(datasetVersion);
        if (truths.isEmpty()) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE,
                    "缺少真实技能（player_ground_truth），该数据集无法做评测");
        }
        Map<Long, Double> trueMmr = new HashMap<>();
        for (Map<String, Object> row : truths) {
            Object pid = row.get("playerId");
            Object tm = row.get("trueMmr");
            if (pid != null && tm != null) {
                trueMmr.put(((Number) pid).longValue(), ((Number) tm).doubleValue());
            }
        }

        List<SimPlayer> sims = new ArrayList<>(players.size());
        for (Player p : players) {
            Double tm = trueMmr.get(p.getId());
            if (tm == null) {
                continue;
            }
            sims.add(new SimPlayer(p.getId(),
                    p.getMmr() == null ? 1500 : p.getMmr().doubleValue(),
                    p.getMmrSigma() == null ? 200 : p.getMmrSigma().doubleValue(),
                    p.getMatchesPlayed() == null ? 0 : p.getMatchesPlayed(),
                    tm));
        }
        if (sims.size() < 10) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "可用玩家不足 10 人");
        }

        // 2) 幂等键：同参数不重复跑（除非 force）
        // 注意：参数 JSON 必须用固定 key 顺序（LinkedHashMap），否则 Map.of 的迭代顺序
        // 会随 JVM 进程变化，导致 paramsHash 在重启后变化、幂等失效。
        Map<String, Object> paramsMap = new LinkedHashMap<>();
        paramsMap.put("matches", dto.getMatches());
        paramsMap.put("seed", dto.getSeed());
        paramsMap.put("datasetVersion", datasetVersion);
        paramsMap.put("epsilon", dto.getEpsilon());
        String paramsJson = toJson(paramsMap);
        String paramsHash = sha1(paramsJson);
        MatchExperiment existing = experimentMapper.findByKey(datasetVersion, algorithm, teamSplit, paramsHash);
        if (existing != null && "SUCCESS".equals(existing.getStatus()) && !Boolean.TRUE.equals(dto.getForce())) {
            log.info("实验已存在（幂等命中）：id={}", existing.getId());
            return detail(existing.getId());
        }

        // 3) 创建/复用记录
        MatchExperiment exp = existing != null ? existing : new MatchExperiment();
        if (existing == null) {
            exp.setName(algorithm + " / " + teamSplit + " / " + dto.getMatches() + "场");
            exp.setDatasetVersion(datasetVersion);
            exp.setAlgorithm(algorithm);
            exp.setTeamSplit(teamSplit);
            exp.setParamsJson(paramsJson);
            exp.setParamsHash(paramsHash);
            exp.setStatus("RUNNING");
            exp.setMatchCount(0);
            exp.setStartedAt(LocalDateTime.now());
            exp.setCreatedBy(UserContext.userId());
            experimentMapper.insert(exp);
        } else {
            experimentMapper.deleteMetrics(existing.getId());
            experimentMapper.updateResult(existing.getId(), "RUNNING", null, 0, null);
        }

        // 4) 跑批
        try {
            RatingModel model;
            Matcher matcher;
            switch (algorithm) {
                case "RANDOM":
                    model = new EloModel();
                    matcher = new RandomMatcher(dto.getSeed());
                    break;
                case "ELO":
                    model = new EloModel();
                    matcher = new EloNearestMatcher(dto.getSeed());
                    break;
                case "GLICKO":
                    model = new GlickoModel();
                    matcher = new EloNearestMatcher(dto.getSeed());
                    break;
                case "HYBRID":
                    model = new EloModel();
                    matcher = new com.arenaops.algo.matching.HybridMatcher(
                            dto.getSeed(), dto.getEpsilon() == null ? 0.1 : dto.getEpsilon());
                    break;
                default:
                    model = new TrueSkillModel();
                    matcher = new TrueSkillMatcher(dto.getSeed());
                    break;
            }
            TeamSplitter splitter;
            if ("LOL_ROLE_BALANCE".equals(teamSplit)) {
                final Map<Long, String> roles = loadPlayerRoles(datasetVersion);
                splitter = new TeamSplitter() {
                    @Override
                    public String name() {
                        return "LOL_ROLE_BALANCE";
                    }

                    @Override
                    public List<List<Rating>> split(List<Rating> players) {
                        return LolRoleBalancer.split(players, roles);
                    }
                };
            } else {
                TeamDivider.Mode mode = "SNAKE".equals(teamSplit)
                        ? TeamDivider.Mode.SNAKE : TeamDivider.Mode.ENUM_OPT;
                splitter = TeamSplitter.of(mode);
            }

            SimulationResult result = MatchSimulator.run(sims, model, matcher, splitter,
                    dto.getMatches(), dto.getSeed());

            // 5) 落库
            List<MatchExperimentMetric> metrics = new ArrayList<>();
            for (Map.Entry<String, Double> e : result.toMetrics().entrySet()) {
                MatchExperimentMetric m = new MatchExperimentMetric();
                m.setExperimentId(exp.getId());
                m.setMetricName(e.getKey());
                m.setMetricValue(BigDecimal.valueOf(e.getValue()));
                metrics.add(m);
            }
            if (!metrics.isEmpty()) {
                experimentMapper.insertMetrics(metrics);
            }
            experimentMapper.updateResult(exp.getId(), "SUCCESS", null, result.getMatches(), LocalDateTime.now());
            // 数据集变了，旧实验标 STALE
            experimentMapper.markStale(datasetVersion);

            log.info("实验完成 id={} {}/{} quality={} mae={} 耗时={}ms",
                    exp.getId(), algorithm, teamSplit,
                    String.format("%.3f", result.getQualityMean()),
                    String.format("%.1f", result.getMae()),
                    result.getDurationMs());
            return detail(exp.getId());
        } catch (BusinessException be) {
            experimentMapper.updateResult(exp.getId(), "FAILED", be.getMessage(), 0, LocalDateTime.now());
            throw be;
        } catch (Exception e) {
            log.error("实验失败", e);
            experimentMapper.updateResult(exp.getId(), "FAILED", e.getMessage(), 0, LocalDateTime.now());
            throw new BusinessException(ErrorCode.INTERNAL, "实验执行失败：" + e.getMessage());
        }
    }

    private Map<Long, String> loadPlayerRoles(String datasetVersion) {
        Map<Long, String> roles = new HashMap<>();
        List<Map<String, Object>> rows = matchPlayerMapper.findRoleCounts(datasetVersion);
        if (rows == null) {
            return roles;
        }
        for (Map<String, Object> row : rows) {
            Object pid = row.get("playerId");
            Object role = row.get("roleName");
            if (pid instanceof Number && role != null) {
                // SQL 已按出场次数降序：每个玩家取第一次出现的（主位置）
                roles.putIfAbsent(((Number) pid).longValue(), role.toString().trim().toUpperCase());
            }
        }
        return roles;
    }

    @Override
    public ExperimentVO detail(Long id) {
        MatchExperiment exp = experimentMapper.findById(id);
        if (exp == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "实验不存在");
        }
        ExperimentVO vo = ExperimentVO.from(exp);
        Map<String, Double> metrics = new LinkedHashMap<>();
        for (MatchExperimentMetric m : experimentMapper.findMetrics(id)) {
            metrics.put(m.getMetricName(), m.getMetricValue() == null ? null : m.getMetricValue().doubleValue());
        }
        vo.setMetrics(metrics);
        return vo;
    }

    @Override
    public List<ExperimentVO> list(String algorithm, String status) {
        List<ExperimentVO> list = new ArrayList<>();
        for (MatchExperiment e : experimentMapper.page(algorithm, status)) {
            list.add(detail(e.getId()));
        }
        return list;
    }

    @Override
    public List<ExperimentVO> compare(String ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请提供实验 ID 列表");
        }
        List<ExperimentVO> list = new ArrayList<>();
        for (String s : ids.split(",")) {
            if (!s.trim().isEmpty()) {
                list.add(detail(Long.parseLong(s.trim())));
            }
        }
        return list;
    }

    // ================= E2 风控评测（真值只允许在本服务装载） =================

    @Override
    public RiskStatsVO riskStats(String datasetVersion) {
        RiskDataset ds = riskFeatureLoader.load(datasetVersion);
        Map<Long, String> labels = loadLabels(ds.getDatasetVersion());
        Map<Long, Boolean> manual = loadManualLabels();
        int n = ds.getFeatures().size();
        boolean[] y = new boolean[n];
        int positive = 0;
        int manualApplied = 0;
        for (int i = 0; i < n; i++) {
            Long pid = ds.getFeatures().get(i).getPlayerId();
            Boolean manualLabel = manual.get(pid);
            if (manualLabel != null) {
                // 人工复核结论（CONFIRMED/REJECTED）回流，覆盖该玩家的真值标签
                y[i] = manualLabel;
                manualApplied++;
            } else {
                String t = labels.get(pid);
                y[i] = t != null && !t.isEmpty();
            }
            if (y[i]) {
                positive++;
            }
        }
        RiskStatsVO vo = new RiskStatsVO();
        vo.setDatasetVersion(ds.getDatasetVersion());
        vo.setTotal(n);
        vo.setPositive(positive);
        vo.setNegative(n - positive);
        vo.setManualConfirmed(riskTaskMapper.countByStatus("CONFIRMED"));
        vo.setManualRejected(riskTaskMapper.countByStatus("REJECTED"));
        vo.setManualLabels(manualApplied);

        List<ScoreRule> rules = riskModelSupport.scoreRules();
        LogisticModel logistic = riskModelSupport.logisticModel();
        String[] models = {RiskModelSupport.MODEL_RULE, RiskModelSupport.MODEL_WEIGHTED,
                RiskModelSupport.MODEL_LOGISTIC};
        for (String model : models) {
            double threshold = riskModelSupport.threshold(model);
            double[] scores = new double[n];
            for (int i = 0; i < n; i++) {
                scores[i] = riskModelSupport.score(model, ds.getFeatures().get(i), rules, logistic, threshold)
                        .getScore();
            }
            boolean[] pred = new boolean[n];
            for (int i = 0; i < n; i++) {
                pred[i] = scores[i] >= threshold;
            }
            RiskStatsVO.ModelStat stat = new RiskStatsVO.ModelStat();
            stat.setModel(model);
            stat.setThreshold(threshold);
            stat.setConfusion(confusion(pred, y));
            stat.setTypeRecall(typeRecall(ds, labels, pred));
            stat.setCurve(thresholdCurve(scores, y));
            stat.setAuc(auc(scores, y));
            vo.getModels().add(stat);
        }
        return vo;
    }

    @Override
    public List<RiskRecalibrateVO> recalibrateRisk(String model) {
        List<String> targets = new ArrayList<>();
        if (model == null || model.trim().isEmpty()) {
            targets.add(RiskModelSupport.MODEL_WEIGHTED);
            targets.add(RiskModelSupport.MODEL_LOGISTIC);
        } else {
            String m = riskModelSupport.normalizeModel(model);
            if (RiskModelSupport.MODEL_RULE.equals(m)) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "规则基线按定义触发，不使用阈值校准");
            }
            targets.add(m);
        }
        RiskDataset ds = riskFeatureLoader.load(null);
        Map<Long, String> labels = loadLabels(ds.getDatasetVersion());
        Map<Long, Boolean> manual = loadManualLabels();
        int n = ds.getFeatures().size();
        boolean[] y = new boolean[n];
        for (int i = 0; i < n; i++) {
            Long pid = ds.getFeatures().get(i).getPlayerId();
            Boolean manualLabel = manual.get(pid);
            if (manualLabel != null) {
                y[i] = manualLabel;
            } else {
                String t = labels.get(pid);
                y[i] = t != null && !t.isEmpty();
            }
        }
        List<ScoreRule> rules = riskModelSupport.scoreRules();
        LogisticModel logistic = riskModelSupport.logisticModel();
        List<RiskRecalibrateVO> out = new ArrayList<>();
        for (String target : targets) {
            double[] scores = new double[n];
            for (int i = 0; i < n; i++) {
                scores[i] = riskModelSupport.score(target, ds.getFeatures().get(i), rules, logistic, 0.0)
                        .getScore();
            }
            int bestTh = 30;
            RiskStatsVO.Confusion best = null;
            for (int th = 30; th <= 90; th += 5) {
                boolean[] pred = new boolean[n];
                for (int i = 0; i < n; i++) {
                    pred[i] = scores[i] >= th;
                }
                RiskStatsVO.Confusion c = confusion(pred, y);
                if (best == null || c.getF1() > best.getF1() + 1e-12
                        || (Math.abs(c.getF1() - best.getF1()) <= 1e-12 && c.getPrecision() > best.getPrecision())) {
                    best = c;
                    bestTh = th;
                }
            }
            double old = riskModelSupport.threshold(target);
            boolean changed = Math.abs(old - bestTh) > 1e-9;
            if (changed) {
                riskModelSupport.updateThreshold(target, bestTh, UserContext.userId());
            }
            RiskRecalibrateVO vo = new RiskRecalibrateVO();
            vo.setModel(target);
            vo.setDatasetVersion(ds.getDatasetVersion());
            vo.setThreshold(bestTh);
            vo.setF1(round4(best.getF1()));
            vo.setPrecision(round4(best.getPrecision()));
            vo.setRecall(round4(best.getRecall()));
            vo.setUpdated(changed);
            out.add(vo);
            log.info("风控阈值校准 model={} old={} new={} f1={}", target, old, bestTh, best.getF1());
        }
        return out;
    }

    @Override
    public Map<String, Long> cheatTypeStats() {
        Map<String, Long> out = new LinkedHashMap<>();
        out.put("AIMBOT", 0L);
        out.put("SUBTLE", 0L);
        out.put("ACTOR", 0L);
        out.put("NORMAL", 0L);
        for (Map<String, Object> row : playerMapper.findGroundTruth(null)) {
            Object ct = row.get("cheatType");
            String type = ct == null ? null : String.valueOf(ct);
            if (type == null || type.isEmpty()) {
                out.merge("NORMAL", 1L, Long::sum);
            } else {
                out.merge(type, 1L, Long::sum);
            }
        }
        return out;
    }

    @Override
    public List<Map<String, Object>> labels() {
        return playerMapper.findGroundTruth(null);
    }

    /**
     * 人工复核标签回流：风险任务 CONFIRMED=正样本、REJECTED=负样本；
     * 同一玩家多次复核时按 handled_at 升序覆盖，保留最新结论。
     */
    private Map<Long, Boolean> loadManualLabels() {
        Map<Long, Boolean> out = new HashMap<>();
        for (RiskTask t : riskTaskMapper.findManualLabels()) {
            if (t.getPlayerId() != null && t.getStatus() != null) {
                out.put(t.getPlayerId(), "CONFIRMED".equals(t.getStatus()));
            }
        }
        return out;
    }

    private Map<Long, String> loadLabels(String datasetVersion) {
        List<Map<String, Object>> rows = playerMapper.findGroundTruth(datasetVersion);
        Map<Long, String> labels = new HashMap<>();
        for (Map<String, Object> row : rows) {
            Object pid = row.get("playerId");
            Object ct = row.get("cheatType");
            if (pid != null) {
                labels.put(((Number) pid).longValue(), ct == null ? null : String.valueOf(ct));
            }
        }
        return labels;
    }

    private RiskStatsVO.Confusion confusion(boolean[] pred, boolean[] y) {
        int tp = 0, fp = 0, fn = 0, tn = 0;
        for (int i = 0; i < y.length; i++) {
            if (pred[i] && y[i]) {
                tp++;
            } else if (pred[i]) {
                fp++;
            } else if (y[i]) {
                fn++;
            } else {
                tn++;
            }
        }
        RiskStatsVO.Confusion c = new RiskStatsVO.Confusion();
        c.setTp(tp);
        c.setFp(fp);
        c.setFn(fn);
        c.setTn(tn);
        double precision = tp + fp == 0 ? 0.0 : (double) tp / (tp + fp);
        double recall = tp + fn == 0 ? 0.0 : (double) tp / (tp + fn);
        double f1 = precision + recall == 0 ? 0.0 : 2 * precision * recall / (precision + recall);
        c.setPrecision(round4(precision));
        c.setRecall(round4(recall));
        c.setF1(round4(f1));
        return c;
    }

    private Map<String, Double> typeRecall(RiskDataset ds, Map<Long, String> labels, boolean[] pred) {
        Map<String, Double> out = new LinkedHashMap<>();
        for (String type : new String[]{"AIMBOT", "SUBTLE", "ACTOR"}) {
            int total = 0;
            int hit = 0;
            for (int i = 0; i < ds.getFeatures().size(); i++) {
                String label = labels.get(ds.getFeatures().get(i).getPlayerId());
                if (type.equals(label)) {
                    total++;
                    if (pred[i]) {
                        hit++;
                    }
                }
            }
            out.put(type, total == 0 ? 0.0 : round4((double) hit / total));
        }
        return out;
    }

    private List<RiskStatsVO.ThresholdPoint> thresholdCurve(double[] scores, boolean[] y) {
        List<RiskStatsVO.ThresholdPoint> curve = new ArrayList<>();
        for (int th = 30; th <= 90; th += 5) {
            boolean[] pred = new boolean[y.length];
            for (int i = 0; i < y.length; i++) {
                pred[i] = scores[i] >= th;
            }
            RiskStatsVO.Confusion c = confusion(pred, y);
            RiskStatsVO.ThresholdPoint p = new RiskStatsVO.ThresholdPoint();
            p.setThreshold(th);
            p.setPrecision(c.getPrecision());
            p.setRecall(c.getRecall());
            p.setF1(c.getF1());
            curve.add(p);
        }
        return curve;
    }

    private double auc(double[] scores, boolean[] y) {
        int pos = 0, neg = 0;
        for (boolean b : y) {
            if (b) {
                pos++;
            } else {
                neg++;
            }
        }
        if (pos == 0 || neg == 0) {
            return 0.5;
        }
        double sum = 0.0;
        for (int i = 0; i < y.length; i++) {
            if (!y[i]) {
                continue;
            }
            for (int j = 0; j < y.length; j++) {
                if (y[j]) {
                    continue;
                }
                if (scores[i] > scores[j]) {
                    sum += 1.0;
                } else if (scores[i] == scores[j]) {
                    sum += 0.5;
                }
            }
        }
        return sum / ((double) pos * neg);
    }

    private double round4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }

    private String toJson(Object o) {
        try {
            return objectMapper.writeValueAsString(o);
        } catch (Exception e) {
            return String.valueOf(o);
        }
    }

    private String sha1(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] d = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(s.hashCode());
        }
    }
}
