package com.arenaops.algo.matching;

import java.util.List;

/**
 * TrueSkill-lite：μ 与 σ² 同时更新（贝叶斯视角）。
 * 与 ELO 的差别在实验里可直接展示：新人 σ 大 → 首局变动大；打多了 σ 收敛 → 变动变小。
 *
 * c² = 2β² + σA² + σB²
 * t  = (μA - μB) / c, E = Φ(t), v = φ(t)/Φ(t), w = v(v + t)
 * μ' = μ + (σ²/c)·v·(S - E)
 * σ'² = σ²·(1 - (σ²/c²)·w)
 */
public class TrueSkillModel implements RatingModel {

    /** β：单局表现波动，标准取值 25/6 */
    private static final double BETA = 25.0 / 6.0;
    private static final double MIN_SIGMA = 15.0;
    private static final double MAX_SIGMA = 350.0;

    @Override
    public String name() {
        return "TRUESKILL";
    }

    @Override
    public double expectedWin(List<Rating> teamA, List<Rating> teamB) {
        double muA = RatingModel.avgMu(teamA);
        double muB = RatingModel.avgMu(teamB);
        double c = Math.sqrt(2 * BETA * BETA
                + RatingModel.avgSigma(teamA) * RatingModel.avgSigma(teamA)
                + RatingModel.avgSigma(teamB) * RatingModel.avgSigma(teamB));
        return normalCdf((muA - muB) / c);
    }

    @Override
    public void update(List<Rating> teamA, List<Rating> teamB, boolean aWins) {
        double muA = RatingModel.avgMu(teamA);
        double muB = RatingModel.avgMu(teamB);
        double varA = sqrtAvgVar(teamA);
        double varB = sqrtAvgVar(teamB);
        double c2 = 2 * BETA * BETA + varA * varA + varB * varB;
        double c = Math.sqrt(c2);
        double t = (muA - muB) / c;
        double e = normalCdf(t);
        double v = normalPdf(t) / Math.max(normalCdf(t), 1e-12);
        double w = v * (v + t);

        apply(teamA, aWins ? 1 : 0, e, v, w, c, c2);
        apply(teamB, aWins ? 0 : 1, 1 - e, v, w, c, c2);
    }

    private void apply(List<Rating> team, int score, double e, double v, double w,
                       double c, double c2) {
        for (Rating r : team) {
            double sigmaSq = r.getSigma() * r.getSigma();
            double muNew = r.getMu() + (sigmaSq / c) * v * (score - e);
            double varNew = sigmaSq * (1 - (sigmaSq / c2) * w);
            double sigmaNew = Math.sqrt(Math.max(varNew, MIN_SIGMA * MIN_SIGMA));
            r.setMu(muNew);
            r.setSigma(Math.min(MAX_SIGMA, sigmaNew));
            r.incGames();
        }
    }

    private double sqrtAvgVar(List<Rating> team) {
        double sum = 0;
        for (Rating r : team) {
            sum += r.getSigma() * r.getSigma();
        }
        return Math.sqrt(sum / team.size());
    }

    // ---- 正态分布工具（Java 无内置 erf，用 Abramowitz-Stegun 近似） ----

    public static double normalPdf(double x) {
        return Math.exp(-0.5 * x * x) / Math.sqrt(2 * Math.PI);
    }

    public static double normalCdf(double x) {
        return 0.5 * (1 + erf(x / Math.sqrt(2)));
    }

    /** 最大误差 ~1.5e-7 */
    public static double erf(double x) {
        double sign = x < 0 ? -1 : 1;
        double ax = Math.abs(x);
        double t = 1.0 / (1.0 + 0.3275911 * ax);
        double y = 1.0 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t
                - 0.284496736) * t + 0.254829592) * t * Math.exp(-ax * ax);
        return sign * y;
    }
}
