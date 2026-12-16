package com.arenaops.algo.tournament;

import java.util.List;

/**
 * 瑞士轮约束校验（C2 不重复交手为硬约束；C4 先后手差 ≤1 也是硬约束，C5 尽量轮换）。
 */
public final class ConstraintChecker {

    private ConstraintChecker() {
    }

    /** C2：是否已交手过 */
    public static boolean hasPlayed(SwissPlayer a, SwissPlayer b) {
        return a.getOpponents().contains(b.getPlayerId())
                || b.getOpponents().contains(a.getPlayerId());
    }

    /** C4：给某选手分配 side（+1=A / -1=B）后，先后手差是否仍 ≤1 */
    public static boolean sideBalanceOk(SwissPlayer p, int side) {
        return Math.abs(p.getSideBalance() + side) <= 1;
    }

    /** 校验一轮配对里没有任何重复对局 */
    public static boolean noRematchInRound(List<Pairing> pairings, List<SwissPlayer> players) {
        for (Pairing p : pairings) {
            if (p.isBye() || p.getPlayerB() == null) {
                continue;
            }
            SwissPlayer a = findByPlayerId(players, p.getPlayerA());
            SwissPlayer b = findByPlayerId(players, p.getPlayerB());
            if (a != null && b != null && hasPlayed(a, b)) {
                return false;
            }
        }
        return true;
    }

    private static SwissPlayer findByPlayerId(List<SwissPlayer> players, long id) {
        for (SwissPlayer p : players) {
            if (p.getPlayerId() == id) {
                return p;
            }
        }
        return null;
    }
}
