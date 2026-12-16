package com.arenaops.algo.economy;

import lombok.Data;

/**
 * 经济模拟参数（由 economy_config 表值 + 本次请求覆盖项组装）。
 *
 * 关键公式（docs/04 §3.1）：
 *   activity_i ~ Beta(alpha, beta)
 *   matches_i(t) ~ Poisson(activity_i * dailyMatches)
 *   income = matches*(matchBase + winRate*winBonus) + Binomial(matches, dropBaseProb*dropRate)*dropValue + questDaily
 *   spend  = Binomial(matches, purchaseProb) * itemAvgPrice * (1 + feeRate) * sinkScale
 *   M_i(t) = max(0, M_i(t-1) + income - spend)
 */
@Data
public class EconomyParams {

    private int days = 30;
    private int runs = 1000;
    private long seed = 20260101L;
    private int playerCount = 500;

    private double initStockMean = 2000.0;
    private double initStockSd = 800.0;

    private double dailyMatches = 6.0;
    private double activityAlpha = 2.0;
    private double activityBeta = 5.0;

    private double matchBase = 120.0;
    private double winBonus = 80.0;
    private double questDaily = 300.0;
    private double dropBaseProb = 0.35;
    private double dropValue = 420.0;

    private double itemAvgPrice = 450.0;
    private double purchaseProb = 0.35;
    private double feeRate = 0.03;

    private double dropRate = 1.0;
    private double sinkScale = 1.0;

    private double warnInflationPct = 15.0;
    private double warnGini = 0.6;
}
