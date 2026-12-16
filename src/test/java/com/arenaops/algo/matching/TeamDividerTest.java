package com.arenaops.algo.matching;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TeamDivider：枚举最优结果必须等于全枚举暴力解；输入合法性校验。
 */
class TeamDividerTest {

    private static List<Rating> tenPlayers() {
        double[] mus = {1512.3, 1487.9, 1533.1, 1462.8, 1501.5,
                1555.2, 1440.6, 1495.0, 1520.4, 1470.2};
        List<Rating> list = new ArrayList<>();
        for (int i = 0; i < mus.length; i++) {
            list.add(new Rating(i + 1, mus[i], 150.0, 10));
        }
        return list;
    }

    /** 独立实现的暴力枚举（与生产代码分开写，避免同源错误） */
    private static double bruteMinGap(List<Rating> players) {
        int n = players.size();
        int half = n / 2;
        int full = (1 << n) - 1;
        double best = Double.MAX_VALUE;
        for (int mask = 0; mask <= full; mask++) {
            if (Integer.bitCount(mask) != half) {
                continue;
            }
            int other = full ^ mask;
            if (mask > other) {
                continue;
            }
            double a = 0, b = 0;
            for (int i = 0; i < n; i++) {
                if ((mask & (1 << i)) != 0) {
                    a += players.get(i).getMu();
                } else {
                    b += players.get(i).getMu();
                }
            }
            best = Math.min(best, Math.abs(a - b));
        }
        return best;
    }

    private static double gapOf(List<List<Rating>> teams) {
        double a = teams.get(0).stream().mapToDouble(Rating::getMu).sum();
        double b = teams.get(1).stream().mapToDouble(Rating::getMu).sum();
        return Math.abs(a - b);
    }

    @Test
    @DisplayName("10 人枚举最优结果等于全枚举暴力最小实力差")
    void enumOptimalEqualsBruteForce() {
        List<Rating> players = tenPlayers();
        List<List<Rating>> teams = TeamDivider.split(players, TeamDivider.Mode.ENUM_OPT);
        assertEquals(5, teams.get(0).size());
        assertEquals(5, teams.get(1).size());
        assertEquals(bruteMinGap(players), gapOf(teams), 1e-9);
    }

    @Test
    @DisplayName("枚举结果覆盖全部玩家且不重复、不遗漏")
    void enumOptimalCoversAllPlayers() {
        List<Rating> players = tenPlayers();
        List<List<Rating>> teams = TeamDivider.split(players, TeamDivider.Mode.ENUM_OPT);
        Set<Long> ids = new HashSet<>();
        for (List<Rating> team : teams) {
            for (Rating r : team) {
                assertTrue(ids.add(r.getPlayerId()), "玩家重复出现: " + r.getPlayerId());
            }
        }
        assertEquals(players.size(), ids.size());
    }

    @Test
    @DisplayName("枚举最优不劣于蛇形分配")
    void enumOptimalNotWorseThanSnake() {
        List<Rating> players = tenPlayers();
        double enumGap = gapOf(TeamDivider.split(players, TeamDivider.Mode.ENUM_OPT));
        double snakeGap = gapOf(TeamDivider.split(players, TeamDivider.Mode.SNAKE));
        assertTrue(enumGap <= snakeGap + 1e-9, "enum=" + enumGap + " snake=" + snakeGap);
    }

    @Test
    @DisplayName("蛇形分配顺序：n=10 时 A 队为第 1/4/5/8/9 名")
    void snakeOrder() {
        List<Rating> players = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            players.add(new Rating(i + 1, 1600 - i * 100, 100.0, 10));
        }
        List<List<Rating>> teams = TeamDivider.split(players, TeamDivider.Mode.SNAKE);
        assertEquals(5800.0, teams.get(0).stream().mapToDouble(Rating::getMu).sum(), 1e-9);
        assertEquals(5700.0, teams.get(1).stream().mapToDouble(Rating::getMu).sum(), 1e-9);
    }

    @Test
    @DisplayName("奇数人数拒绝划分（BR-06 只做偶数局）")
    void oddPlayerCountRejected() {
        List<Rating> players = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            players.add(new Rating(i + 1, 1500, 100, 1));
        }
        assertThrows(IllegalArgumentException.class,
                () -> TeamDivider.split(players, TeamDivider.Mode.ENUM_OPT));
    }
}
