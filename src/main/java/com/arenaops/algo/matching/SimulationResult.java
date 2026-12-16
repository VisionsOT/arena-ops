package com.arenaops.algo.matching;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 一次匹配实验的结果。metrics 用有序 Map，直接落库到 match_experiment_metric。
 */
@Data
public class SimulationResult {

    private String algorithm;
    private String teamSplit;
    private String matcher;
    private int matches;
    private long durationMs;

    /** 关键指标 */
    private double qualityMean;      // 平均质量分（队伍平衡，越高越公平）
    private double balancedPct;      // 质量分 >= 0.9 的占比（%）
    private double winrateDev;       // 胜率偏离：|观测 A 胜率 - 预测 A 胜率|
    private double mae;              // 评分误差：mean(|μ - trueμ|)
    private double rmse;             // 均方根误差
    private double avgMmrGap;        // 两队平均 μ 差
    private double avgSelectedGap;   // 被选中 10 人内部 μ 极差（同局实力离散度）
    private double poolSd;           // 被选中 10 人 μ 标准差
    private double trueGapMean;      // 分队后真实实力差（评测真值，关键指标）
    private double stompPct;         // 碾压率：真实实力差 > 150 的对局占比（%）
    private int distinctPlayers;     // 参与过匹配的人数

    public Map<String, Double> toMetrics() {
        Map<String, Double> m = new LinkedHashMap<>();
        m.put("quality_mean", round(qualityMean));
        m.put("balanced_pct", round(balancedPct));
        m.put("pool_gap", round(avgSelectedGap));
        m.put("pool_sd", round(poolSd));
        m.put("true_gap", round(trueGapMean));
        m.put("stomp_pct", round(stompPct));
        m.put("winrate_dev", round(winrateDev));
        m.put("mae", round(mae));
        m.put("rmse", round(rmse));
        m.put("avg_mmr_gap", round(avgMmrGap));
        m.put("distinct_players", (double) distinctPlayers);
        m.put("matches", (double) matches);
        m.put("duration_ms", (double) durationMs);
        return m;
    }

    private static double round(double v) {
        return Math.round(v * 1e6) / 1e6;
    }
}
