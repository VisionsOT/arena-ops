package com.arenaops.algo.matching;

/**
 * 模拟用玩家：在 Rating 之上携带"真实技能"。
 * 真实技能只存在于评测场景（player_ground_truth），业务链路不允许读取。
 */
public class SimPlayer extends Rating {

    private final double trueMu;

    public SimPlayer(long playerId, double mu, double sigma, int games, double trueMu) {
        super(playerId, mu, sigma, games);
        this.trueMu = trueMu;
    }

    public double getTrueMu() {
        return trueMu;
    }
}
