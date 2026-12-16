package com.arenaops.service.impl;

import com.arenaops.algo.matching.EloModel;
import com.arenaops.algo.matching.EloNearestMatcher;
import com.arenaops.algo.matching.GlickoModel;
import com.arenaops.algo.matching.MatchSimulator;
import com.arenaops.algo.matching.Matcher;
import com.arenaops.algo.matching.RandomMatcher;
import com.arenaops.algo.matching.RatingModel;
import com.arenaops.algo.matching.SimPlayer;
import com.arenaops.algo.matching.SimulationResult;
import com.arenaops.algo.matching.TeamDivider;
import com.arenaops.algo.matching.TrueSkillMatcher;
import com.arenaops.algo.matching.TrueSkillModel;
import com.arenaops.common.BusinessException;
import com.arenaops.common.ErrorCode;
import com.arenaops.common.UserContext;
import com.arenaops.dto.MatchExperimentDTO;
import com.arenaops.entity.MatchExperiment;
import com.arenaops.entity.MatchExperimentMetric;
import com.arenaops.entity.Player;
import com.arenaops.mapper.MatchExperimentMapper;
import com.arenaops.mapper.PlayerMapper;
import com.arenaops.service.ExperimentService;
import com.arenaops.vo.ExperimentVO;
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
        if (!List.of("SNAKE", "ENUM_OPT").contains(teamSplit)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的分队策略：" + teamSplit);
        }

        // 1) 数据集与玩家
        List<Player> players = playerMapper.findAllForSimulation(dto.getDatasetVersion());
        if (players.isEmpty()) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "没有可用玩家数据，请先导入数据集");
        }
        String datasetVersion = dto.getDatasetVersion() != null && !dto.getDatasetVersion().isEmpty()
                ? dto.getDatasetVersion()
                : players.get(0).getDatasetVersion();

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
        String paramsJson = toJson(Map.of(
                "matches", dto.getMatches(), "seed", dto.getSeed(),
                "datasetVersion", datasetVersion, "epsilon", dto.getEpsilon()));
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
            TeamDivider.Mode mode = "SNAKE".equals(teamSplit)
                    ? TeamDivider.Mode.SNAKE : TeamDivider.Mode.ENUM_OPT;

            SimulationResult result = MatchSimulator.run(sims, model, matcher, mode,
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
