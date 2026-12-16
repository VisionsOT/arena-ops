package com.arenaops.algo.economy;

import lombok.Data;

/**
 * 单次蒙特卡洛运行（一个 seed）的逐日结果。
 */
@Data
public class EconomyRunResult {

    private double[] totalStock;
    private double[] inflow;
    private double[] outflow;
    private double[] gini;
    private double[] p99Share;

    private double inflationRate;
    private double turnover;
}
