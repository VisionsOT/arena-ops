package com.arenaops.algo.matching;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Glicko：RD 随对局增加单调下降；期望胜率随分差单调。
 */
class GlickoTest {

    private static List<Rating> team(Rating r) {
        return Collections.singletonList(r);
    }

    @Test
    @DisplayName("对局数增加时 RD 单调下降并最终收敛")
    void rdDecreasesMonotonically() {
        GlickoModel model = new GlickoModel();
        Rating player = new Rating(1, 1500, 350, 0);
        double prev = player.getSigma();
        for (int i = 0; i < 30; i++) {
            Rating opponent = new Rating(100 + i, 1500, 200, 50);
            model.update(team(player), team(opponent), i % 2 == 0);
            double now = player.getSigma();
            assertTrue(now <= prev + 1e-9,
                    "第 " + (i + 1) + " 局 RD 上升: " + prev + " -> " + now);
            prev = now;
        }
        assertTrue(prev < 350.0, "RD 应低于初始值");
        assertTrue(prev >= 30.0, "RD 不应低于下界 30");
        assertEquals(30, player.getGames());
    }

    @Test
    @DisplayName("期望胜率：同分 0.5，高分方更大")
    void expectedWinMonotonic() {
        GlickoModel model = new GlickoModel();
        Rating a = new Rating(1, 1500, 200, 10);
        Rating same = new Rating(2, 1500, 200, 10);
        Rating weak = new Rating(3, 1400, 200, 10);
        Rating strong = new Rating(4, 1600, 200, 10);

        assertEquals(0.5, model.expectedWin(team(a), team(same)), 1e-12);
        double vsWeak = model.expectedWin(team(a), team(weak));
        double vsStrong = model.expectedWin(team(a), team(strong));
        assertTrue(vsWeak > 0.5);
        assertTrue(vsStrong < 0.5);
        assertTrue(vsWeak > vsStrong);
    }
}
