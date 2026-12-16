package com.arenaops.algo.matching;

/**
 * 玩家评分：匹配与实验统一使用的最小数据单元。
 * mu 为技能均值（ELO 分 / Glicko r / TrueSkill μ），sigma 为不确定度（Glicko RD / TrueSkill σ）。
 */
public class Rating {

    private final long playerId;
    private double mu;
    private double sigma;
    private int games;

    public Rating(long playerId, double mu, double sigma, int games) {
        this.playerId = playerId;
        this.mu = mu;
        this.sigma = sigma;
        this.games = games;
    }

    public long getPlayerId() {
        return playerId;
    }

    public double getMu() {
        return mu;
    }

    public double getSigma() {
        return sigma;
    }

    public int getGames() {
        return games;
    }

    public void setMu(double mu) {
        this.mu = mu;
    }

    public void setSigma(double sigma) {
        this.sigma = sigma;
    }

    public void incGames() {
        this.games++;
    }

    @Override
    public String toString() {
        return "Rating{" + playerId + ", mu=" + String.format("%.1f", mu) + "}";
    }
}
