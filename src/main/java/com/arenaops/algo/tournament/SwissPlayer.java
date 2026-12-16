package com.arenaops.algo.tournament;

import lombok.Data;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 瑞士轮选手状态（纯算法模型）。service 从 tournament_pairing 历史重建。
 */
@Data
public class SwissPlayer {

    private long playerId;
    /** 种子号，越小种子越高（排序最后一级 tie-break） */
    private int seed;
    private double points;
    private double buchholz;
    private double sb;
    private int wins;
    private int losses;
    private int byes;
    /** 先后手差：#A 先手 - #B 后手 */
    private int sideBalance;
    /** 最近一轮所在侧：1=A（先手） -1=B（后手） 0=未下过 */
    private int lastSide;
    private boolean hadBye;
    /** 已交手过的对手（用于 C2 硬约束） */
    private Set<Long> opponents = new HashSet<>();
    /** 历史对局（用于 Buchholz / SB） */
    private List<GameScore> games = new ArrayList<>();

    @Data
    public static class GameScore {
        private long opponentId;
        private double score;

        public GameScore() {
        }

        public GameScore(long opponentId, double score) {
            this.opponentId = opponentId;
            this.score = score;
        }
    }
}
