package com.arenaops.algo.risk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 风控特征提取输入：一个玩家的观测值 + 按时间升序的对局明细。
 */
public class PlayerBehavior {

    private final long playerId;
    private final double mmr;
    private final int accountDays;
    private final int reportCount30d;
    private final List<BehaviorMatch> matches;

    public PlayerBehavior(long playerId, double mmr, int accountDays,
                          int reportCount30d, List<BehaviorMatch> matches) {
        this.playerId = playerId;
        this.mmr = mmr;
        this.accountDays = accountDays;
        this.reportCount30d = reportCount30d;
        this.matches = matches == null ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(matches));
    }

    public long getPlayerId() {
        return playerId;
    }

    public double getMmr() {
        return mmr;
    }

    public int getAccountDays() {
        return accountDays;
    }

    public int getReportCount30d() {
        return reportCount30d;
    }

    /** 必须按对局时间升序 */
    public List<BehaviorMatch> getMatches() {
        return matches;
    }
}
