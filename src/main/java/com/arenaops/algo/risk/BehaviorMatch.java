package com.arenaops.algo.risk;

/**
 * 风控特征提取输入：玩家的一局行为明细（从 match_player 读取，不含真值）。
 */
public class BehaviorMatch {

    private final int result;
    private final double accuracy;
    private final double apm;
    private final double eventCount;
    private final double deaths;
    private final double damage;

    public BehaviorMatch(int result, double accuracy, double apm,
                         double eventCount, double deaths, double damage) {
        this.result = result;
        this.accuracy = accuracy;
        this.apm = apm;
        this.eventCount = eventCount;
        this.deaths = deaths;
        this.damage = damage;
    }

    public int getResult() {
        return result;
    }

    public double getAccuracy() {
        return accuracy;
    }

    public double getApm() {
        return apm;
    }

    public double getEventCount() {
        return eventCount;
    }

    public double getDeaths() {
        return deaths;
    }

    public double getDamage() {
        return damage;
    }
}
