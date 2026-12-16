package com.arenaops.vo;

import lombok.Data;

/**
 * 瑞士轮积分榜一行。
 */
@Data
public class StandingVO {

    private int rank;
    private long playerId;
    private String nickname;
    private int seed;
    private double points;
    private int wins;
    private int losses;
    private int byes;
    private double buchholz;
    private double sb;
    private int sideBalance;
}
