package com.arenaops.algo.matching;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ELO：同分对局 ±K/2、期望胜率单调、K 衰减生效。
 */
class EloTest {

    private static List<Rating> team(Rating r) {
        return java.util.Collections.singletonList(r);
    }

    @Test
    @DisplayName("同分对局：games=50 时 K=16，胜者 +8 / 败者 -8")
    void equalRatingGainAndLoss() {
        EloModel model = new EloModel();
        Rating a = new Rating(1, 1500, 200, 50);
        Rating b = new Rating(2, 1500, 200, 50);
        model.update(team(a), team(b), true);
        // E=0.5，S-E=0.5；K = max(10, 32*50/(50+50)) = 16 → ±8
        assertEquals(1508.0, a.getMu(), 1e-9);
        assertEquals(1492.0, b.getMu(), 1e-9);
        assertEquals(51, a.getGames());
        assertEquals(51, b.getGames());
    }

    @Test
    @DisplayName("新手保护：games=0 时 K=40，同分对局 +/-20")
    void provisionalK() {
        EloModel model = new EloModel();
        Rating a = new Rating(1, 1500, 200, 0);
        Rating b = new Rating(2, 1500, 200, 0);
        model.update(team(a), team(b), true);
        assertEquals(1520.0, a.getMu(), 1e-9);
        assertEquals(1480.0, b.getMu(), 1e-9);
    }

    @Test
    @DisplayName("K 随对局数衰减：同分对局胜者增益递减")
    void kDecaysWithGames() {
        EloModel model = new EloModel();
        Rating a50 = new Rating(1, 1500, 200, 50);
        Rating b50 = new Rating(2, 1500, 200, 50);
        model.update(team(a50), team(b50), true);

        Rating a200 = new Rating(3, 1500, 200, 200);
        Rating b200 = new Rating(4, 1500, 200, 200);
        model.update(team(a200), team(b200), true);

        double gain50 = a50.getMu() - 1500.0;
        double gain200 = a200.getMu() - 1500.0;
        assertTrue(gain50 > gain200, "gain50=" + gain50 + " gain200=" + gain200);
        // games=200 时 K = max(10, 1600/250=6.4) = 10，同分胜者收益 K/2 = 5
        assertEquals(5.0, gain200, 1e-9);
    }

    @Test
    @DisplayName("期望胜率随分差单调：分越高越接近 1，且同分=0.5")
    void expectedWinMonotonic() {
        EloModel model = new EloModel();
        Rating base = new Rating(1, 1500, 200, 10);
        Rating same = new Rating(2, 1500, 200, 10);
        Rating weak = new Rating(3, 1400, 200, 10);
        Rating strong = new Rating(4, 1600, 200, 10);

        assertEquals(0.5, model.expectedWin(team(base), team(same)), 1e-12);
        double vsWeak = model.expectedWin(team(base), team(weak));
        double vsStrong = model.expectedWin(team(base), team(strong));
        assertTrue(vsWeak > 0.5);
        assertTrue(vsStrong < 0.5);
        assertTrue(vsWeak > vsStrong);
    }

    @Test
    @DisplayName("B 队获胜时评分对称变化")
    void bWinsSymmetric() {
        EloModel model = new EloModel();
        Rating a = new Rating(1, 1500, 200, 50);
        Rating b = new Rating(2, 1500, 200, 50);
        model.update(team(a), team(b), false);
        assertEquals(1492.0, a.getMu(), 1e-9);
        assertEquals(1508.0, b.getMu(), 1e-9);
    }
}
