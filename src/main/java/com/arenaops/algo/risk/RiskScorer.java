package com.arenaops.algo.risk;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 风控打分器（纯算法）：
 *   - 规则基线：f1_z > 3.0 或 (f3 > 0.25 且 账号天数 < 30) → FLAG
 *   - 可解释加权：score = Σ wᵢ · normᵢ / 100，normᵢ ∈ [0, scoreCap]，总分 0~100
 *   - 逻辑回归：标准化后 sigmoid(w·x + b)，输出概率
 *
 * 归一化参数必须与 tools/train_risk_model.py 保持一致（Z_K=4.0 / WIN_JUMP_SD=0.11 / F7_DENSITY_MAX=0.08）。
 */
public final class RiskScorer {

    public static final double Z_K = 4.0;
    public static final double WIN_JUMP_SD = 0.11;
    public static final double F7_DENSITY_MAX = 0.08;
    public static final double DEFAULT_F1_THRESHOLD = 3.0;
    public static final double DEFAULT_F3_THRESHOLD = 0.25;
    public static final double NEW_ACCOUNT_DAYS = 30.0;

    private RiskScorer() {
    }

    // ---------------- 加权模型 ----------------

    /** 单特征归一化到 [0,100]（尚未应用 scoreCap）。 */
    public static double normalizeFeature(String ruleCode, RiskFeatures f) {
        switch (ruleCode) {
            case "F1":
                return zCenter(f.getHitRateZ());
            case "F2":
                return zCenter(f.getStabilityZ());
            case "F3":
                return normWinJump(f.getWinRateJump());
            case "F4":
                return zCenter(f.getClutchLiftZ());
            case "F5":
                return zCenter(f.getEventEntropyZ());
            case "F6":
                return normAccountDays(f.getAccountDays());
            case "F7":
                return normReportDensity(f.getReportDensity());
            case "F8":
                return zCenter(f.getEfficiencyZ());
            default:
                return 0.0;
        }
    }

    public static double weightedScore(RiskFeatures f, Collection<ScoreRule> rules) {
        double score = 0.0;
        for (ScoreRule r : rules) {
            if (r == null || !r.isEnabled()) {
                continue;
            }
            double norm = Math.min(normalizeFeature(r.getRuleCode(), f), r.getScoreCap());
            score += r.getWeight() * norm / 100.0;
        }
        return score;
    }

    /**
     * 可解释性输出：每个规则的得分贡献（按规则顺序），总和等于 weightedScore。
     */
    public static Map<String, Double> weightedContributions(RiskFeatures f, Collection<ScoreRule> rules) {
        Map<String, Double> out = new LinkedHashMap<>();
        for (ScoreRule r : rules) {
            if (r == null || !r.isEnabled()) {
                continue;
            }
            double norm = Math.min(normalizeFeature(r.getRuleCode(), f), r.getScoreCap());
            out.put(r.getRuleCode(), r.getWeight() * norm / 100.0);
        }
        return out;
    }

    /** 触发分最高的规则（作为 risk_task.rule_code 的主触发规则）。 */
    public static String topRule(Map<String, Double> contributions) {
        String top = null;
        double max = -1.0;
        for (Map.Entry<String, Double> e : contributions.entrySet()) {
            if (e.getValue() > max) {
                max = e.getValue();
                top = e.getKey();
            }
        }
        return top;
    }

    public static double zCenter(double z) {
        return clamp(50.0 + 50.0 * z / Z_K, 0.0, 100.0);
    }

    public static double normWinJump(double jump) {
        return clamp(50.0 + 50.0 * (jump / WIN_JUMP_SD) / Z_K, 0.0, 100.0);
    }

    public static double normAccountDays(double accountDays) {
        return clamp((NEW_ACCOUNT_DAYS - accountDays) / 15.0 * 100.0, 0.0, 100.0);
    }

    public static double normReportDensity(double density) {
        return clamp(density / F7_DENSITY_MAX * 100.0, 0.0, 100.0);
    }

    // ---------------- 规则基线 ----------------

    public static double thresholdOf(Collection<ScoreRule> rules, String code, double defaultValue) {
        for (ScoreRule r : rules) {
            if (r != null && code.equals(r.getRuleCode()) && r.getThreshold() != null) {
                return r.getThreshold();
            }
        }
        return defaultValue;
    }

    /**
     * 规则基线（docs/04 §2.2 ①）：
     * if (hitRateZ > 3.0 || (winRateJump > 0.25 && accountDays < 30)) return FLAG;
     */
    public static boolean ruleFlag(RiskFeatures f, Collection<ScoreRule> rules) {
        double f1Th = thresholdOf(rules, "F1", DEFAULT_F1_THRESHOLD);
        double f3Th = thresholdOf(rules, "F3", DEFAULT_F3_THRESHOLD);
        return f.getHitRateZ() > f1Th
                || (f.getWinRateJump() > f3Th && f.getAccountDays() < NEW_ACCOUNT_DAYS);
    }

    public static double ruleScore(RiskFeatures f, Collection<ScoreRule> rules) {
        return ruleFlag(f, rules) ? 100.0 : 0.0;
    }

    // ---------------- 逻辑回归（在线推理） ----------------

    public static double logisticProbability(RiskFeatures f, LogisticModel model) {
        double[] x = f.toArray();
        double z = model.getIntercept();
        for (int i = 0; i < x.length && i < model.getCoef().length; i++) {
            double mean = i < model.getMean().length ? model.getMean()[i] : 0.0;
            double std = i < model.getStd().length ? model.getStd()[i] : 0.0;
            if (std < 1e-12) {
                std = 1.0;
            }
            z += model.getCoef()[i] * (x[i] - mean) / std;
        }
        return sigmoid(z);
    }

    public static double logisticScore(RiskFeatures f, LogisticModel model) {
        return logisticProbability(f, model) * 100.0;
    }

    /** 逻辑回归的可解释性输出：各特征对 logit 的贡献（coef · 标准化 x）。 */
    public static Map<String, Double> logisticContributions(RiskFeatures f, LogisticModel model) {
        Map<String, Double> out = new LinkedHashMap<>();
        double[] x = f.toArray();
        for (int i = 0; i < x.length && i < model.getCoef().length; i++) {
            double mean = i < model.getMean().length ? model.getMean()[i] : 0.0;
            double std = i < model.getStd().length ? model.getStd()[i] : 0.0;
            if (std < 1e-12) {
                std = 1.0;
            }
            out.put("F" + (i + 1), model.getCoef()[i] * (x[i] - mean) / std);
        }
        return out;
    }

    public static double sigmoid(double z) {
        if (z >= 0) {
            return 1.0 / (1.0 + Math.exp(-z));
        }
        double e = Math.exp(z);
        return e / (1.0 + e);
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
