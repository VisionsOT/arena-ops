package com.arenaops.algo.matching;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TrueSkill-lite：σ 随对局下降；两个新人互打后 σ 同时下降。
 */
class TrueSkillTest {

    private static List<Rating> team(Rating r) {
        return Collections.singletonList(r);
    }

    @Test
    @DisplayName("两个新人互打后 σ 同时下降，胜者 μ 升、败者 μ 降")
    void twoNewcomersSigmaDecrease() {
        TrueSkillModel model = new TrueSkillModel();
        Rating a = new Rating(1, 1500, 350, 0);
        Rating b = new Rating(2, 1500, 350, 0);
        double beforeA = a.getSigma();
        double beforeB = b.getSigma();

        model.update(team(a), team(b), true);

        assertTrue(a.getSigma() < beforeA, "胜者 σ 应下降");
        assertTrue(b.getSigma() < beforeB, "败者 σ 应下降");
        assertTrue(a.getMu() > 1500.0, "胜者 μ 应上升");
        assertTrue(b.getMu() < 1500.0, "败者 μ 应下降");
        assertEquals(1, a.getGames());
        assertEquals(1, b.getGames());
    }

    @Test
    @DisplayName("连续对局 σ 单调下降且不低于下界")
    void sigmaDecreasesOverMatches() {
        TrueSkillModel model = new TrueSkillModel();
        Rating a = new Rating(1, 1500, 350, 0);
        Rating b = new Rating(2, 1500, 350, 0);
        double prev = a.getSigma();
        for (int i = 0; i < 20; i++) {
            model.update(team(a), team(b), i % 2 == 0);
            assertTrue(a.getSigma() <= prev + 1e-9, "σ 不应上升");
            prev = a.getSigma();
        }
        assertTrue(prev < 350.0);
        assertTrue(prev >= 15.0);
    }

    @Test
    @DisplayName("同分对局期望胜率 0.5；正态 CDF 精度")
    void expectedWinAndNormalCdf() {
        TrueSkillModel model = new TrueSkillModel();
        Rating a = new Rating(1, 1500, 200, 10);
        Rating b = new Rating(2, 1500, 200, 10);
        assertEquals(0.5, model.expectedWin(team(a), team(b)), 1e-7);
        assertEquals(0.5, TrueSkillModel.normalCdf(0), 1e-7);
        assertTrue(TrueSkillModel.normalCdf(1.0) > 0.84);
        assertTrue(TrueSkillModel.normalCdf(-1.0) < 0.16);
        assertEquals(0.0, TrueSkillModel.erf(0), 1e-8);
    }
}
