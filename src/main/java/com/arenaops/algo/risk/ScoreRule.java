package com.arenaops.algo.risk;

/**
 * 风控规则参数（来自 risk_rule 表）：加权模型的权重 / 阈值 / 分值上限。
 */
public class ScoreRule {

    private String ruleCode;
    private double weight;
    private Double threshold;
    private int scoreCap = 100;
    private boolean enabled = true;

    public ScoreRule() {
    }

    public ScoreRule(String ruleCode, double weight, Double threshold, int scoreCap, boolean enabled) {
        this.ruleCode = ruleCode;
        this.weight = weight;
        this.threshold = threshold;
        this.scoreCap = scoreCap;
        this.enabled = enabled;
    }

    public String getRuleCode() {
        return ruleCode;
    }

    public void setRuleCode(String ruleCode) {
        this.ruleCode = ruleCode;
    }

    public double getWeight() {
        return weight;
    }

    public void setWeight(double weight) {
        this.weight = weight;
    }

    public Double getThreshold() {
        return threshold;
    }

    public void setThreshold(Double threshold) {
        this.threshold = threshold;
    }

    public int getScoreCap() {
        return scoreCap;
    }

    public void setScoreCap(int scoreCap) {
        this.scoreCap = scoreCap;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
}
