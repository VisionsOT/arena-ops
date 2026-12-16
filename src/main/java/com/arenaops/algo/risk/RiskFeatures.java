package com.arenaops.algo.risk;

/**
 * 8 维风控特征（已按 docs/04 §2.1 完成 robust z / 统计量计算）。
 *
 * 原始特征顺序（与 tools/train_risk_model.py 的 FEATURE_NAMES 一致）：
 *   f1 命中率 z-score（同段位桶）
 *   f2 操作稳定性 z-score（APM 标准差取负）
 *   f3 胜率跃迁（近 20 场胜率 - 历史胜率）
 *   f4 关键局/高光局提升（近 20 场 top4 命中率均值 - 中位数，单位：百分点）
 *   f5 事件间隔熵代理 z-score（数据集无 match_event 时，用每局关键事件数均值的负 z 代理）
 *   f6 账号资历（账号天数）
 *   f7 举报密度（近 30 天被举报数 / 对局数）
 *   f8 效能异常 z-score（死亡/输出比，同段位桶）
 */
public class RiskFeatures {

    public static final String[] FEATURE_NAMES = {
            "f1_hit_z", "f2_stability_z", "f3_win_jump", "f4_clutch_lift",
            "f5_event_entropy_z", "f6_account_days", "f7_report_density", "f8_efficiency_z"
    };

    private long playerId;
    private int matches;

    private double hitRateZ;
    private double stabilityZ;
    private double winRateJump;
    private double clutchLift;
    private double clutchLiftZ;
    private double eventEntropyZ;
    private double accountDays;
    private double reportDensity;
    private double efficiencyZ;

    /** 与训练脚本一致的原始特征向量，顺序见 FEATURE_NAMES。 */
    public double[] toArray() {
        return new double[]{
                hitRateZ, stabilityZ, winRateJump, clutchLift,
                eventEntropyZ, accountDays, reportDensity, efficiencyZ
        };
    }

    public long getPlayerId() {
        return playerId;
    }

    public void setPlayerId(long playerId) {
        this.playerId = playerId;
    }

    public int getMatches() {
        return matches;
    }

    public void setMatches(int matches) {
        this.matches = matches;
    }

    public double getHitRateZ() {
        return hitRateZ;
    }

    public void setHitRateZ(double hitRateZ) {
        this.hitRateZ = hitRateZ;
    }

    public double getStabilityZ() {
        return stabilityZ;
    }

    public void setStabilityZ(double stabilityZ) {
        this.stabilityZ = stabilityZ;
    }

    public double getWinRateJump() {
        return winRateJump;
    }

    public void setWinRateJump(double winRateJump) {
        this.winRateJump = winRateJump;
    }

    public double getClutchLift() {
        return clutchLift;
    }

    public void setClutchLift(double clutchLift) {
        this.clutchLift = clutchLift;
    }

    public double getClutchLiftZ() {
        return clutchLiftZ;
    }

    public void setClutchLiftZ(double clutchLiftZ) {
        this.clutchLiftZ = clutchLiftZ;
    }

    public double getEventEntropyZ() {
        return eventEntropyZ;
    }

    public void setEventEntropyZ(double eventEntropyZ) {
        this.eventEntropyZ = eventEntropyZ;
    }

    public double getAccountDays() {
        return accountDays;
    }

    public void setAccountDays(double accountDays) {
        this.accountDays = accountDays;
    }

    public double getReportDensity() {
        return reportDensity;
    }

    public void setReportDensity(double reportDensity) {
        this.reportDensity = reportDensity;
    }

    public double getEfficiencyZ() {
        return efficiencyZ;
    }

    public void setEfficiencyZ(double efficiencyZ) {
        this.efficiencyZ = efficiencyZ;
    }
}
