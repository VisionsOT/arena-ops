package com.arenaops.algo.matching;

import java.util.List;

/**
 * 评分模型统一接口：三种算法实现同一套语义，便于在同一批数据上做对照实验。
 */
public interface RatingModel {

    String name();

    /** 用两队平均评分预测 A 队胜率 */
    double expectedWin(List<Rating> teamA, List<Rating> teamB);

    /** 赛后更新（原地修改） */
    void update(List<Rating> teamA, List<Rating> teamB, boolean aWins);

    static double avgMu(List<Rating> team) {
        return team.stream().mapToDouble(Rating::getMu).average().orElse(1500);
    }

    static double avgSigma(List<Rating> team) {
        return team.stream().mapToDouble(Rating::getSigma).average().orElse(200);
    }
}
