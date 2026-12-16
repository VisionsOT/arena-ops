package com.arenaops.algo.tournament;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 瑞士轮：32 人 5 轮无重复配对、每人每轮一次、先后手差 ≤1；奇数人轮空正确。
 */
class SwissPairingTest {

    private static List<SwissPlayer> players(int n) {
        List<SwissPlayer> list = new ArrayList<>();
        for (int i = 1; i <= n; i++) {
            SwissPlayer p = new SwissPlayer();
            p.setPlayerId(i);
            p.setSeed(i);
            list.add(p);
        }
        return list;
    }

    private static SwissPlayer find(List<SwissPlayer> players, long id) {
        for (SwissPlayer p : players) {
            if (p.getPlayerId() == id) {
                return p;
            }
        }
        throw new AssertionError("player not found: " + id);
    }

    private static void applyRound(List<SwissPlayer> players, List<Pairing> pairings, int roundNo) {
        for (Pairing p : pairings) {
            SwissPlayer a = find(players, p.getPlayerA());
            if (p.getPlayerB() == null) {
                a.setPoints(a.getPoints() + 1.0);
                a.setWins(a.getWins() + 1);
                a.setByes(a.getByes() + 1);
                a.setHadBye(true);
                continue;
            }
            SwissPlayer b = find(players, p.getPlayerB());
            boolean aWins = (a.getPlayerId() + b.getPlayerId() + roundNo) % 2 == 0;
            double sa = aWins ? 1.0 : 0.0;
            double sb = aWins ? 0.0 : 1.0;
            a.setPoints(a.getPoints() + sa);
            b.setPoints(b.getPoints() + sb);
            if (aWins) {
                a.setWins(a.getWins() + 1);
                b.setLosses(b.getLosses() + 1);
            } else {
                b.setWins(b.getWins() + 1);
                a.setLosses(a.getLosses() + 1);
            }
            a.getOpponents().add(b.getPlayerId());
            b.getOpponents().add(a.getPlayerId());
            a.getGames().add(new SwissPlayer.GameScore(b.getPlayerId(), sa));
            b.getGames().add(new SwissPlayer.GameScore(a.getPlayerId(), sb));
            a.setSideBalance(a.getSideBalance() + 1); // A 为先手
            b.setSideBalance(b.getSideBalance() - 1);
            a.setLastSide(1);
            b.setLastSide(-1);
        }
    }

    @Test
    @DisplayName("32 人 5 轮：无重复对局、每轮每人恰好一次、先后手差 ≤1")
    void thirtyTwoPlayersFiveRounds() {
        List<SwissPlayer> players = players(32);
        Set<String> seenPairs = new HashSet<>();
        for (int round = 1; round <= 5; round++) {
            List<Pairing> pairings = SwissPairing.pair(players);
            assertEquals(16, pairings.size(), "round " + round);
            Set<Long> once = new HashSet<>();
            for (Pairing p : pairings) {
                assertFalse(p.isBye());
                assertNotNull(p.getPlayerB());
                assertTrue(once.add(p.getPlayerA()), "duplicate player A: " + p.getPlayerA());
                assertTrue(once.add(p.getPlayerB()), "duplicate player B: " + p.getPlayerB());
                long lo = Math.min(p.getPlayerA(), p.getPlayerB());
                long hi = Math.max(p.getPlayerA(), p.getPlayerB());
                String key = lo + "-" + hi;
                assertTrue(seenPairs.add(key), "重复对局: " + key + " in round " + round);
            }
            assertEquals(32, once.size());

            // 本轮生成时必须满足不重复交手（在更新历史前校验）
            assertTrue(ConstraintChecker.noRematchInRound(pairings, players));
            applyRound(players, pairings, round);
            for (SwissPlayer p : players) {
                assertTrue(Math.abs(p.getSideBalance()) <= 1,
                        "player " + p.getPlayerId() + " sideBalance=" + p.getSideBalance());
            }
        }
    }

    @Test
    @DisplayName("奇数人：最低分且未轮空者轮空，bye 置 playerB=null")
    void oddPlayersGetBye() {
        List<SwissPlayer> players = players(9);
        players.get(0).setPoints(2.0);
        players.get(1).setPoints(2.0);
        List<Pairing> pairings = SwissPairing.pair(players);
        assertEquals(5, pairings.size());
        long byes = pairings.stream().filter(Pairing::isBye).count();
        assertEquals(1, byes);
        Pairing bye = pairings.stream().filter(Pairing::isBye).findFirst().orElseThrow();
        assertNotNull(bye);
        assertEquals(null, bye.getPlayerB());
        // 其余 8 人各出现一次
        Set<Long> used = new HashSet<>();
        for (Pairing p : pairings) {
            assertTrue(used.add(p.getPlayerA()));
            if (p.getPlayerB() != null) {
                assertTrue(used.add(p.getPlayerB()));
            }
        }
        assertEquals(9, used.size());
        // 同为 0 分的选手中应选种子号最大的（最弱）
        SwissPlayer byePlayer = find(players, bye.getPlayerA());
        assertEquals(9, byePlayer.getSeed());
    }

    @Test
    @DisplayName("已轮空过的玩家不重复轮空")
    void noDoubleBye() {
        List<SwissPlayer> players = players(5);
        // 选手 5 已轮空过，其余同分时本轮应给 4
        find(players, 5).setHadBye(true);
        find(players, 5).setByes(1);
        List<Pairing> pairings = SwissPairing.pair(players);
        Pairing bye = pairings.stream().filter(Pairing::isBye).findFirst().orElseThrow();
        assertEquals(4L, bye.getPlayerA());
    }

    @Test
    @DisplayName("约束校验：已交手返回 true；先后手超界返回 false")
    void constraintChecker() {
        List<SwissPlayer> players = players(2);
        players.get(0).getOpponents().add(2L);
        assertTrue(ConstraintChecker.hasPlayed(players.get(0), players.get(1)));
        assertTrue(ConstraintChecker.hasPlayed(players.get(1), players.get(0)));
        players.get(0).setSideBalance(1);
        assertTrue(ConstraintChecker.sideBalanceOk(players.get(0), -1));
        assertFalse(ConstraintChecker.sideBalanceOk(players.get(0), 1));
    }
}
