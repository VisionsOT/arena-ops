package com.arenaops.service;

import com.arenaops.algo.risk.LogisticModel;
import com.arenaops.algo.risk.RiskFeatures;
import com.arenaops.algo.risk.RiskScorer;
import com.arenaops.algo.risk.ScoreRule;
import com.arenaops.common.BusinessException;
import com.arenaops.common.ErrorCode;
import com.arenaops.dto.RiskScoreResult;
import com.arenaops.entity.RiskRule;
import com.arenaops.mapper.RiskRuleMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 风控模型参数装载与打分封装：
 *  - risk_rule 表读取 F1~F8 权重/阈值，以及 THRESHOLD_* 全局阈值行
 *  - risk_model.json 读取逻辑回归系数（classpath，训练脚本导出）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RiskModelSupport {

    public static final String MODEL_RULE = "RULE";
    public static final String MODEL_WEIGHTED = "WEIGHTED";
    public static final String MODEL_LOGISTIC = "LOGISTIC";

    public static final String THRESHOLD_WEIGHTED_CODE = "THRESHOLD_WEIGHTED";
    public static final String THRESHOLD_LOGISTIC_CODE = "THRESHOLD_LOGISTIC";
    public static final double DEFAULT_WEIGHTED_THRESHOLD = 55.0;
    public static final double DEFAULT_LOGISTIC_THRESHOLD = 35.0;

    private final RiskRuleMapper riskRuleMapper;
    private final ObjectMapper objectMapper;

    private volatile LogisticModel cachedModel;

    /** F1~F8 特征规则（排除 THRESHOLD_* 配置行） */
    public List<RiskRule> featureRules() {
        List<RiskRule> out = new ArrayList<>();
        for (RiskRule r : riskRuleMapper.findAll()) {
            if (isFeatureRule(r.getRuleCode())) {
                out.add(r);
            }
        }
        return out;
    }

    public List<ScoreRule> scoreRules() {
        List<ScoreRule> out = new ArrayList<>();
        for (RiskRule r : featureRules()) {
            out.add(new ScoreRule(r.getRuleCode(),
                    r.getWeight() == null ? 0.0 : r.getWeight().doubleValue(),
                    r.getThreshold() == null ? null : r.getThreshold().doubleValue(),
                    r.getScoreCap() == null ? 100 : r.getScoreCap(),
                    r.getEnabled() != null && r.getEnabled() == 1));
        }
        return out;
    }

    public static boolean isFeatureRule(String code) {
        return code != null && code.length() == 2 && code.charAt(0) == 'F'
                && Character.isDigit(code.charAt(1));
    }

    public LogisticModel logisticModel() {
        if (cachedModel == null) {
            synchronized (this) {
                if (cachedModel == null) {
                    try (InputStream in = getClass().getClassLoader().getResourceAsStream("risk_model.json")) {
                        if (in == null) {
                            throw new BusinessException(ErrorCode.INTERNAL, "缺少 risk_model.json，请先运行 tools/train_risk_model.py");
                        }
                        cachedModel = objectMapper.readValue(in, LogisticModel.class);
                    } catch (BusinessException e) {
                        throw e;
                    } catch (Exception e) {
                        throw new BusinessException(ErrorCode.INTERNAL, "加载 risk_model.json 失败：" + e.getMessage());
                    }
                }
            }
        }
        return cachedModel;
    }

    public String normalizeModel(String model) {
        String m = model == null || model.trim().isEmpty() ? MODEL_WEIGHTED : model.trim().toUpperCase();
        if (!MODEL_RULE.equals(m) && !MODEL_WEIGHTED.equals(m) && !MODEL_LOGISTIC.equals(m)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的风控模型：" + model);
        }
        return m;
    }

    public double threshold(String model) {
        switch (model) {
            case MODEL_WEIGHTED:
                return thresholdFromConfig(THRESHOLD_WEIGHTED_CODE, DEFAULT_WEIGHTED_THRESHOLD);
            case MODEL_LOGISTIC:
                return thresholdFromConfig(THRESHOLD_LOGISTIC_CODE, DEFAULT_LOGISTIC_THRESHOLD);
            case MODEL_RULE:
                return 100.0;
            default:
                throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的风控模型：" + model);
        }
    }

    private double thresholdFromConfig(String code, double defaultValue) {
        RiskRule rule = riskRuleMapper.findByCode(code);
        if (rule == null || rule.getThreshold() == null) {
            return defaultValue;
        }
        return rule.getThreshold().doubleValue();
    }

    public void updateThreshold(String model, double threshold, Long updatedBy) {
        String code;
        String name;
        switch (model) {
            case MODEL_WEIGHTED:
                code = THRESHOLD_WEIGHTED_CODE;
                name = "加权模型判定阈值";
                break;
            case MODEL_LOGISTIC:
                code = THRESHOLD_LOGISTIC_CODE;
                name = "逻辑回归判定阈值";
                break;
            default:
                return;
        }
        RiskRule existing = riskRuleMapper.findByCode(code);
        if (existing == null) {
            RiskRule r = new RiskRule();
            r.setRuleCode(code);
            r.setFeatureName(name);
            r.setWeight(BigDecimal.ZERO);
            r.setThreshold(BigDecimal.valueOf(threshold));
            r.setScoreCap(100);
            r.setEnabled(1);
            r.setDescription("由 recalibrate 自动校准");
            r.setUpdatedBy(updatedBy);
            riskRuleMapper.insert(r);
        } else {
            riskRuleMapper.updateThresholdByCode(code, BigDecimal.valueOf(threshold), updatedBy);
        }
    }

    public RiskScoreResult score(String model, RiskFeatures f, List<ScoreRule> rules,
                                 LogisticModel logistic, double threshold) {
        RiskScoreResult result = new RiskScoreResult();
        result.setModel(model);
        String[] codes = {"F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8"};
        double[] raw = f.toArray();
        for (int i = 0; i < codes.length; i++) {
            result.getRaw().put(codes[i], raw[i]);
            result.getNormalized().put(codes[i], RiskScorer.normalizeFeature(codes[i], f));
        }
        switch (model) {
            case MODEL_RULE:
                result.setFlagged(RiskScorer.ruleFlag(f, rules));
                result.setScore(result.isFlagged() ? 100.0 : 0.0);
                double f1Th = RiskScorer.thresholdOf(rules, "F1", RiskScorer.DEFAULT_F1_THRESHOLD);
                double f3Th = RiskScorer.thresholdOf(rules, "F3", RiskScorer.DEFAULT_F3_THRESHOLD);
                String code = f.getHitRateZ() > f1Th ? "F1" : "F3";
                result.setRuleCode(code);
                result.getContributions().putAll(RiskScorer.weightedContributions(f, rules));
                break;
            case MODEL_LOGISTIC: {
                Map<String, Double> contrib = RiskScorer.logisticContributions(f, logistic);
                result.getContributions().putAll(contrib);
                double score = RiskScorer.logisticScore(f, logistic);
                result.setScore(score);
                result.setFlagged(score >= threshold);
                result.setRuleCode(RiskScorer.topRule(contrib));
                break;
            }
            default: {
                Map<String, Double> contrib = RiskScorer.weightedContributions(f, rules);
                result.getContributions().putAll(contrib);
                double score = RiskScorer.weightedScore(f, rules);
                result.setScore(score);
                result.setFlagged(score >= threshold);
                result.setRuleCode(RiskScorer.topRule(contrib));
                break;
            }
        }
        return result;
    }
}
