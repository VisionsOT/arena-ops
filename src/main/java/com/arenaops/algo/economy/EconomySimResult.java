package com.arenaops.algo.economy;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 蒙特卡洛聚合结果：每天总存量的 P5/P50/P95 分位带 + 汇总指标。
 */
@Data
public class EconomySimResult {

    private List<DailyPoint> daily = new ArrayList<>();

    /** 30 日通胀率（%）——各 run 通胀率的均值 */
    private double inflationRate;
    /** 期末基尼系数——各 run 均值 */
    private double gini;
    /** 期末前 1% 持有占比——各 run 均值 */
    private double p99Share;
    /** 周转率——日均消耗 / 日均存量 */
    private double turnover;

    private String warnFlag;

    @Data
    public static class DailyPoint {
        private int dayNo;
        private double stockP05;
        private double stockP50;
        private double stockP95;
        private double inflow;
        private double outflow;
        private double gini;
        private double p99Share;
    }
}
