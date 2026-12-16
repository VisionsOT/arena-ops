package com.arenaops.algo.tournament;

import lombok.Data;

/**
 * 一轮中的一个配对；playerB == null 表示轮空（bye）。
 */
@Data
public class Pairing {

    private long playerA;
    private Long playerB;
    private boolean bye;

    public Pairing() {
    }

    public Pairing(long playerA, Long playerB, boolean bye) {
        this.playerA = playerA;
        this.playerB = playerB;
        this.bye = bye;
    }
}
