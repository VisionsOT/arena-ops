package com.arenaops.algo.economy;

import java.util.Random;

/**
 * 单次经济模拟（纯算法，无 IO）。
 * 注意：随机来源只有一个 Random，玩家/天/玩家循环顺序固定，同 seed 同参数结果逐位一致。
 */
public final class EconomyModel {

    private EconomyModel() {
    }

    public static EconomyRunResult simulate(EconomyParams p, long seed) {
        Random rng = new Random(seed);
        int n = Math.max(1, p.getPlayerCount());
        int days = Math.max(1, p.getDays());

        double[] stock = new double[n];
        double[] activity = new double[n];
        for (int i = 0; i < n; i++) {
            stock[i] = logNormal(rng, p.getInitStockMean(), p.getInitStockSd());
        }
        for (int i = 0; i < n; i++) {
            activity[i] = beta(rng, p.getActivityAlpha(), p.getActivityBeta());
        }
        double initialTotal = 0.0;
        for (double v : stock) {
            initialTotal += v;
        }

        double[] totalStock = new double[days];
        double[] inflow = new double[days];
        double[] outflow = new double[days];
        double[] gini = new double[days];
        double[] p99 = new double[days];

        double dropProb = clamp(p.getDropBaseProb() * p.getDropRate(), 0.0, 1.0);
        double purchaseProb = clamp(p.getPurchaseProb(), 0.0, 1.0);
        double spendFactor = Math.max(0.0, p.getSinkScale()) * (1.0 + p.getFeeRate());

        for (int d = 0; d < days; d++) {
            double dayIn = 0.0;
            double dayOut = 0.0;
            for (int i = 0; i < n; i++) {
                int matches = poisson(rng, activity[i] * p.getDailyMatches());
                int wins = binomial(rng, matches, 0.5);
                int drops = binomial(rng, matches, dropProb);
                double income = matches * p.getMatchBase()
                        + wins * p.getWinBonus()
                        + drops * p.getDropValue()
                        + p.getQuestDaily();
                int purchases = binomial(rng, matches, purchaseProb);
                double spend = purchases * p.getItemAvgPrice() * spendFactor;
                stock[i] = Math.max(0.0, stock[i] + income - spend);
                dayIn += income;
                dayOut += spend;
            }
            double sum = 0.0;
            for (double v : stock) {
                sum += v;
            }
            totalStock[d] = sum;
            inflow[d] = dayIn;
            outflow[d] = dayOut;
            gini[d] = Metrics.gini(stock);
            p99[d] = Metrics.p99Share(stock);
        }

        EconomyRunResult res = new EconomyRunResult();
        res.setTotalStock(totalStock);
        res.setInflow(inflow);
        res.setOutflow(outflow);
        res.setGini(gini);
        res.setP99Share(p99);
        res.setInflationRate(Metrics.inflation(initialTotal, totalStock[days - 1]));
        res.setTurnover(Metrics.turnover(outflow, totalStock));
        return res;
    }

    /** LogNormal 参数化：由目标均值/标准差反推底层 mu/sigma */
    static double logNormal(Random rng, double mean, double sd) {
        if (mean <= 0.0) {
            return 0.0;
        }
        double m = mean;
        double s = Math.max(0.0, sd);
        double sigma2 = Math.log(1.0 + (s * s) / (m * m));
        double sigma = Math.sqrt(Math.max(0.0, sigma2));
        double mu = Math.log(m) - sigma2 / 2.0;
        return Math.exp(mu + sigma * rng.nextGaussian());
    }

    /** Beta(a,b) = Gamma(a,1) / (Gamma(a,1) + Gamma(b,1)) */
    static double beta(Random rng, double alpha, double beta) {
        double a = Math.max(1e-6, alpha);
        double b = Math.max(1e-6, beta);
        double x = gamma(rng, a);
        double y = gamma(rng, b);
        if (x + y <= 0.0) {
            return 0.5;
        }
        return x / (x + y);
    }

    /** Marsaglia-Tsang Gamma(shape, 1) */
    static double gamma(Random rng, double shape) {
        if (shape < 1.0) {
            double u = rng.nextDouble();
            return gamma(rng, shape + 1.0) * Math.pow(Math.max(u, 1e-15), 1.0 / shape);
        }
        double d = shape - 1.0 / 3.0;
        double c = 1.0 / Math.sqrt(9.0 * d);
        while (true) {
            double x;
            double v;
            do {
                x = rng.nextGaussian();
                v = 1.0 + c * x;
            } while (v <= 0.0);
            v = v * v * v;
            double u = rng.nextDouble();
            if (u < 1.0 - 0.0331 * x * x * x * x) {
                return d * v;
            }
            if (Math.log(Math.max(u, 1e-300)) < 0.5 * x * x + d * (1.0 - v + Math.log(v))) {
                return d * v;
            }
        }
    }

    /** Knuth 泊松采样（lambda 较小，单局场景足够） */
    static int poisson(Random rng, double lambda) {
        if (lambda <= 0.0) {
            return 0;
        }
        double limit = Math.exp(-lambda);
        double product = 1.0;
        int k = 0;
        do {
            k++;
            product *= rng.nextDouble();
        } while (product > limit);
        return k - 1;
    }

    static int binomial(Random rng, int n, double p) {
        if (n <= 0 || p <= 0.0) {
            return 0;
        }
        if (p >= 1.0) {
            return n;
        }
        int count = 0;
        for (int i = 0; i < n; i++) {
            if (rng.nextDouble() < p) {
                count++;
            }
        }
        return count;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
