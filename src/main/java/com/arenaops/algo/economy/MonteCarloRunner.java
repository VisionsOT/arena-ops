package com.arenaops.algo.economy;

import java.util.ArrayList;
import java.util.List;

/**
 * 蒙特卡洛聚合：run ∈ [0, runs)，每次 seed = baseSeed + run；
 * 输出每天总存量的 P5/P50/P95 分位带与汇总指标。
 */
public final class MonteCarloRunner {

    private MonteCarloRunner() {
    }

    public static EconomySimResult run(EconomyParams params) {
        int runs = Math.max(1, params.getRuns());
        int days = Math.max(1, params.getDays());
        double[][] stocksByDay = new double[days][runs];
        double[] inflowSum = new double[days];
        double[] outflowSum = new double[days];
        double[] giniSum = new double[days];
        double[] p99Sum = new double[days];
        double[] inflation = new double[runs];
        double[] endGini = new double[runs];
        double[] endP99 = new double[runs];
        double[] turnover = new double[runs];

        long baseSeed = params.getSeed();
        for (int r = 0; r < runs; r++) {
            EconomyRunResult one = EconomyModel.simulate(params, baseSeed + r);
            for (int d = 0; d < days; d++) {
                stocksByDay[d][r] = one.getTotalStock()[d];
                inflowSum[d] += one.getInflow()[d];
                outflowSum[d] += one.getOutflow()[d];
                giniSum[d] += one.getGini()[d];
                p99Sum[d] += one.getP99Share()[d];
            }
            inflation[r] = one.getInflationRate();
            endGini[r] = one.getGini()[days - 1];
            endP99[r] = one.getP99Share()[days - 1];
            turnover[r] = one.getTurnover();
        }

        EconomySimResult result = new EconomySimResult();
        List<EconomySimResult.DailyPoint> daily = new ArrayList<>(days);
        for (int d = 0; d < days; d++) {
            EconomySimResult.DailyPoint p = new EconomySimResult.DailyPoint();
            p.setDayNo(d + 1);
            p.setStockP05(Metrics.quantile(stocksByDay[d], 0.05));
            p.setStockP50(Metrics.quantile(stocksByDay[d], 0.50));
            p.setStockP95(Metrics.quantile(stocksByDay[d], 0.95));
            p.setInflow(inflowSum[d] / runs);
            p.setOutflow(outflowSum[d] / runs);
            p.setGini(giniSum[d] / runs);
            p.setP99Share(p99Sum[d] / runs);
            daily.add(p);
        }
        result.setDaily(daily);
        result.setInflationRate(Metrics.mean(inflation));
        result.setGini(Metrics.mean(endGini));
        result.setP99Share(Metrics.mean(endP99));
        result.setTurnover(Metrics.mean(turnover));

        List<String> flags = new ArrayList<>();
        if (result.getInflationRate() > params.getWarnInflationPct()) {
            flags.add("INFLATION");
        }
        if (result.getGini() > params.getWarnGini()) {
            flags.add("GINI");
        }
        result.setWarnFlag(flags.isEmpty() ? null : String.join(",", flags));
        return result;
    }
}
