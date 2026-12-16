package com.arenaops.algo.matching;

import java.util.List;

/**
 * ELO（基线模型）
 * E = 1 / (1 + 10^((Rb - Ra)/400))，R' = R + K(S - E)
 *
 * 两点工程细节（否则基线会被"不公平地打败"）：
 * 1) 新人保护：对局数 < 30 时 K = 40，让新人快速到位；
 * 2) K 衰减：K = max(10, 32·50/(50+games))。若不衰减，在"双方评分相近"的对局里
 *    E≈0.5、胜负各 ±K/2，评分会变成随机游走而无法收敛（E1 实验已复现该现象）。
 */
public class EloModel implements RatingModel {

    private static final double PROVISIONAL_K = 40.0;
    private static final int PROVISIONAL_GAMES = 30;
    private static final double MIN_K = 10.0;
    private static final double K_HALF_LIFE = 50.0;

    @Override
    public String name() {
        return "ELO";
    }

    private double kOf(int games) {
        if (games < PROVISIONAL_GAMES) {
            return PROVISIONAL_K;
        }
        return Math.max(MIN_K, 32.0 * K_HALF_LIFE / (K_HALF_LIFE + games));
    }

    @Override
    public double expectedWin(List<Rating> teamA, List<Rating> teamB) {
        double ra = RatingModel.avgMu(teamA);
        double rb = RatingModel.avgMu(teamB);
        return 1.0 / (1.0 + Math.pow(10, (rb - ra) / 400.0));
    }

    @Override
    public void update(List<Rating> teamA, List<Rating> teamB, boolean aWins) {
        double e = expectedWin(teamA, teamB);
        for (Rating r : teamA) {
            double k = kOf(r.getGames());
            r.setMu(r.getMu() + k * ((aWins ? 1 : 0) - e));
            r.incGames();
        }
        for (Rating r : teamB) {
            double k = kOf(r.getGames());
            r.setMu(r.getMu() + k * ((aWins ? 0 : 1) - (1 - e)));
            r.incGames();
        }
    }
}
