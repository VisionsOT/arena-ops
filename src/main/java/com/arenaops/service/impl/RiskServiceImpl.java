package com.arenaops.service.impl;

import com.arenaops.algo.risk.LogisticModel;
import com.arenaops.algo.risk.RiskFeatures;
import com.arenaops.algo.risk.ScoreRule;
import com.arenaops.common.BusinessException;
import com.arenaops.common.Constants;
import com.arenaops.common.ErrorCode;
import com.arenaops.common.PageResult;
import com.arenaops.common.UserContext;
import com.arenaops.dto.ConfirmRiskDTO;
import com.arenaops.dto.PunishmentCreateDTO;
import com.arenaops.dto.RejectRiskDTO;
import com.arenaops.dto.RiskDataset;
import com.arenaops.dto.RiskRuleUpdateDTO;
import com.arenaops.dto.RiskScanDTO;
import com.arenaops.dto.RiskScoreResult;
import com.arenaops.entity.MatchPlayer;
import com.arenaops.entity.Player;
import com.arenaops.entity.Punishment;
import com.arenaops.entity.RiskRule;
import com.arenaops.entity.RiskTask;
import com.arenaops.game.MethodRegistry;
import com.arenaops.mapper.GameMatchMapper;
import com.arenaops.mapper.PlayerMapper;
import com.arenaops.mapper.RiskRuleMapper;
import com.arenaops.mapper.RiskTaskMapper;
import com.arenaops.service.PunishmentService;
import com.arenaops.service.RiskFeatureLoader;
import com.arenaops.service.RiskModelSupport;
import com.arenaops.service.RiskService;
import com.arenaops.vo.RiskScanVO;
import com.arenaops.vo.RiskTaskDetailVO;
import com.arenaops.vo.RiskTaskVO;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 风控业务实现。
 * 说明：本服务只读取 player / game_match / match_player 观测数据，绝不访问 player_ground_truth；
 *      E2 评测与阈值校准在 ExperimentService 中完成（真值仅评测使用）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RiskServiceImpl implements RiskService {

    private final RiskFeatureLoader featureLoader;
    private final RiskModelSupport modelSupport;
    private final RiskTaskMapper riskTaskMapper;
    private final RiskRuleMapper riskRuleMapper;
    private final PlayerMapper playerMapper;
    private final GameMatchMapper gameMatchMapper;
    private final PunishmentService punishmentService;
    private final MethodRegistry methodRegistry;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public RiskScanVO scan(RiskScanDTO dto) {
        String model = modelSupport.normalizeModel(dto == null ? null : dto.getModel());
        String datasetVersion = dto == null ? null : dto.getDatasetVersion();
        double threshold = dto != null && dto.getThreshold() != null
                ? dto.getThreshold().doubleValue()
                : modelSupport.threshold(model);
        RiskDataset dataset = featureLoader.load(datasetVersion);
        // 通用风控方法不限数据集；未来 GAME_SPECIFIC 风控方法按 dataset 的 gameCode 校验
        methodRegistry.assertMethodAllowed(model, dataset.getDatasetVersion());
        List<ScoreRule> rules = modelSupport.scoreRules();
        LogisticModel logistic = RiskModelSupport.MODEL_LOGISTIC.equals(model)
                ? modelSupport.logisticModel() : null;

        RiskScanVO vo = new RiskScanVO();
        vo.setDatasetVersion(dataset.getDatasetVersion());
        vo.setModel(model);
        vo.setThreshold(threshold);
        for (RiskFeatures f : dataset.getFeatures()) {
            vo.setScanned(vo.getScanned() + 1);
            RiskScoreResult score = modelSupport.score(model, f, rules, logistic, threshold);
            if (!score.isFlagged()) {
                continue;
            }
            vo.setFlagged(vo.getFlagged() + 1);
            if (riskTaskMapper.countPending(f.getPlayerId(), model, dataset.getDatasetVersion()) > 0) {
                vo.setSkipped(vo.getSkipped() + 1);
                continue;
            }
            Player player = dataset.getPlayerMap().get(f.getPlayerId());
            RiskTask task = new RiskTask();
            task.setPlayerId(f.getPlayerId());
            task.setRuleCode(score.getRuleCode());
            task.setScore(BigDecimal.valueOf(score.getScore()).setScale(2, RoundingMode.HALF_UP));
            task.setModelType(model);
            task.setFeaturesJson(toJson(score.toFeaturePayload()));
            task.setEvidenceJson(toJson(buildEvidence(player, f, model, threshold)));
            task.setStatus("PENDING");
            task.setDatasetVersion(dataset.getDatasetVersion());
            riskTaskMapper.insert(task);
            vo.setCreated(vo.getCreated() + 1);
            vo.getTasks().add(RiskTaskVO.from(task, player));
        }
        log.info("风控扫描完成 dataset={} model={} threshold={} scanned={} flagged={} created={} skipped={}",
                dataset.getDatasetVersion(), model, threshold, vo.getScanned(), vo.getFlagged(),
                vo.getCreated(), vo.getSkipped());
        return vo;
    }

    private Map<String, Object> buildEvidence(Player player, RiskFeatures f, String model, double threshold) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("playerId", f.getPlayerId());
        if (player != null) {
            map.put("nickname", player.getNickname());
            map.put("gameUid", player.getGameUid());
            map.put("reportCount30d", player.getReportCount30d());
        }
        map.put("model", model);
        map.put("threshold", threshold);
        map.put("matchesPlayed", f.getMatches());
        List<Map<String, Object>> recent = new ArrayList<>();
        for (MatchPlayer mp : gameMatchMapper.findRecentByPlayer(f.getPlayerId(), 10)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("matchId", mp.getMatchId());
            m.put("result", mp.getResult());
            m.put("accuracy", mp.getAccuracy());
            m.put("apm", mp.getApm());
            m.put("deaths", mp.getDeaths());
            m.put("damage", mp.getDamage());
            recent.add(m);
        }
        map.put("recentMatches", recent);
        return map;
    }

    @Override
    public PageResult<RiskTaskVO> page(String status, String modelType, BigDecimal minScore,
                                       Long playerId, int page, int size) {
        int pageNum = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), Constants.MAX_PAGE_SIZE);
        PageHelper.startPage(pageNum, pageSize);
        List<RiskTask> rows = riskTaskMapper.page(trimUpper(status), trimUpper(modelType), minScore, playerId);
        PageInfo<RiskTask> info = new PageInfo<>(rows);
        Map<Long, Player> cache = new HashMap<>();
        List<RiskTaskVO> vos = new ArrayList<>(info.getList().size());
        for (RiskTask t : info.getList()) {
            Player p = cache.computeIfAbsent(t.getPlayerId(), playerMapper::findById);
            vos.add(RiskTaskVO.from(t, p));
        }
        return PageResult.of(vos, info.getTotal(), pageNum, pageSize);
    }

    @Override
    public RiskTaskDetailVO detail(Long id) {
        RiskTask task = riskTaskMapper.findById(id);
        if (task == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "风险任务不存在");
        }
        Player player = playerMapper.findById(task.getPlayerId());
        RiskTaskDetailVO vo = new RiskTaskDetailVO();
        vo.setTask(RiskTaskVO.from(task, player));
        vo.setFeatures(parseJson(task.getFeaturesJson()));
        vo.setEvidence(parseJson(task.getEvidenceJson()));
        if (task.getPunishmentId() != null) {
            vo.setPunishment(punishmentService.detail(task.getPunishmentId()));
        }
        return vo;
    }

    @Override
    @Transactional
    public void confirm(Long id, ConfirmRiskDTO dto) {
        RiskTask task = riskTaskMapper.findByIdForUpdate(id);
        if (task == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "风险任务不存在");
        }
        if (!"PENDING".equals(task.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "该任务已处理，当前状态：" + task.getStatus());
        }
        String reason = dto.getReason() == null ? "" : dto.getReason().trim();
        if (reason.length() < 10) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "复核理由需不少于 10 字");
        }
        if (task.getEvidenceJson() == null || task.getEvidenceJson().trim().isEmpty()) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "缺少证据，不能确认处罚");
        }
        PunishmentCreateDTO create = new PunishmentCreateDTO();
        create.setPlayerId(task.getPlayerId());
        create.setType(dto.getType());
        create.setReason(reason);
        create.setDays(dto.getDays());
        Punishment punishment = punishmentService.create(create, task.getId());
        int updated = riskTaskMapper.updateConfirm(id, UserContext.userId(), reason,
                punishment.getId(), LocalDateTime.now());
        if (updated == 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "任务状态已变化，请刷新后重试");
        }
        log.info("风险任务确认 id={} playerId={} punishmentId={} operator={}",
                id, task.getPlayerId(), punishment.getId(), UserContext.userId());
    }

    @Override
    @Transactional
    public void reject(Long id, RejectRiskDTO dto) {
        RiskTask task = riskTaskMapper.findByIdForUpdate(id);
        if (task == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "风险任务不存在");
        }
        if (!"PENDING".equals(task.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "该任务已处理，当前状态：" + task.getStatus());
        }
        String reason = dto.getReason() == null ? "" : dto.getReason().trim();
        if (reason.length() < 10) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "驳回理由需不少于 10 字");
        }
        int updated = riskTaskMapper.updateReject(id, UserContext.userId(), reason, LocalDateTime.now());
        if (updated == 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "任务状态已变化，请刷新后重试");
        }
        log.info("风险任务驳回 id={} playerId={} operator={}", id, task.getPlayerId(), UserContext.userId());
    }

    @Override
    public List<RiskRule> rules() {
        return modelSupport.featureRules();
    }

    @Override
    @Transactional
    public RiskRule updateRule(Long id, RiskRuleUpdateDTO dto) {
        RiskRule rule = riskRuleMapper.findById(id);
        if (rule == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "规则不存在");
        }
        if (!RiskModelSupport.isFeatureRule(rule.getRuleCode())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "只能修改 F1~F8 特征规则");
        }
        if (dto.getWeight() != null) {
            if (dto.getWeight().doubleValue() < 0) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "权重不能为负");
            }
            rule.setWeight(dto.getWeight());
        }
        if (dto.getThreshold() != null) {
            rule.setThreshold(dto.getThreshold());
        }
        if (dto.getScoreCap() != null) {
            if (dto.getScoreCap() < 0 || dto.getScoreCap() > 100) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "分值上限需在 0~100 之间");
            }
            rule.setScoreCap(dto.getScoreCap());
        }
        if (dto.getEnabled() != null) {
            if (dto.getEnabled() != 0 && dto.getEnabled() != 1) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "enabled 只能是 0 或 1");
            }
            rule.setEnabled(dto.getEnabled());
        }
        if (dto.getDescription() != null) {
            rule.setDescription(dto.getDescription());
        }
        rule.setUpdatedBy(UserContext.userId());
        riskRuleMapper.updateRule(rule);
        return riskRuleMapper.findById(id);
    }

    private Map<String, Object> parseJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (Exception e) {
            log.warn("解析任务 JSON 失败: {}", e.getMessage());
            return null;
        }
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.INTERNAL, "JSON 序列化失败：" + e.getMessage());
        }
    }

    private String trimUpper(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim().toUpperCase();
        return t.isEmpty() ? null : t;
    }
}
