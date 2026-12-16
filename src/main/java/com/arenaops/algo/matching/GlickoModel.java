package com.arenaops.algo.matching;

import java.util.List;

/**
 * Glicko（简化版，1 名对手 + 队伍平均）
 * 相比 ELO 多维护一个不确定度 RD：新人对局少 → RD 大 → 更新幅度大；对局多 → RD 小 → 趋于稳定。
 */
public class GlickoModel implements RatingModel {

    private static final double Q = Math.log(10) / 400.0;
    private static final double MIN_RD = 30.0;
    private static final double MAX_RD = 350.0;

    @Override
    public String name() {
        return "GLICKO";
    }

    @Override
    public double expectedWin(List<Rating> teamA, List<Rating> teamB) {
        double ra = RatingModel.avgMu(teamA);
        double rb = RatingModel.avgMu(teamB);
        double g = g(RatingModel.avgSigma(teamB));
        return 1.0 / (1.0 + Math.pow(10, -g * (ra - rb) / 400.0));
    }

    @Override
    public void update(List<Rating> teamA, List<Rating> teamB, boolean aWins) {
        updateTeam(teamA, teamB, aWins);
        updateTeam(teamB, teamA, !aWins);
    }

    private void updateTeam(List<Rating> team, List<Rating> opponent, boolean win) {
        double rOpp = RatingModel.avgMu(opponent);
        double rdOpp = RatingModel.avgSigma(opponent);
        double g = g(rdOpp);
        for (Rating r : team) {
            double e = 1.0 / (1.0 + Math.pow(10, -g * (r.getMu() - rOpp) / 400.0));
            double dSq = 1.0 / (Q * Q * g * g * e * (1 - e));
            double rd = clamp(r.getSigma());
            double rNew = r.getMu() + Q / (1.0 / (rd * rd) + 1.0 / dSq) * g * ((win ? 1 : 0) - e);
            double rdNew = Math.sqrt(1.0 / (1.0 / (rd * rd) + 1.0 / dSq));
            r.setMu(rNew);
            r.setSigma(clamp(rdNew));
            r.incGames();
        }
    }

    private double g(double rd) {
        return 1.0 / Math.sqrt(1.0 + 3.0 * Q * Q * rd * rd / (Math.PI * Math.PI));
    }

    private double clamp(double rd) {
        return Math.max(MIN_RD, Math.min(MAX_RD, rd));
    }
}
