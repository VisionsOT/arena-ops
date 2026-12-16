package com.arenaops.algo.tournament;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 破同分：Buchholz / SB 与手算表一致；排序键 积分→Buchholz→SB→种子。
 */
class TieBreakerTest {

    private static SwissPlayer p(long id, int seed, double points) {
        SwissPlayer x = new SwissPlayer();
        x.setPlayerId(id);
        x.setSeed(seed);
        x.setPoints(points);
        return x;
    }

    @Test
    @DisplayName("三人循环赛：Buchholz/SB 手算一致")
    void buchholzAndSbHandCalculation() {
        // A 胜 B、胜 C；B 胜 C
        SwissPlayer a = p(1, 1, 2);
        SwissPlayer b = p(2, 2, 1);
        SwissPlayer c = p(3, 3, 0);
        a.getGames().add(new SwissPlayer.GameScore(2, 1.0));
        a.getGames().add(new SwissPlayer.GameScore(3, 1.0));
        b.getGames().add(new SwissPlayer.GameScore(1, 0.0));
        b.getGames().add(new SwissPlayer.GameScore(3, 1.0));
        c.getGames().add(new SwissPlayer.GameScore(1, 0.0));
        c.getGames().add(new SwissPlayer.GameScore(2, 0.0));

        TieBreaker.compute(List.of(a, b, c));
        assertEquals(1.0, a.getBuchholz(), 1e-12);
        assertEquals(2.0, b.getBuchholz(), 1e-12);
        assertEquals(3.0, c.getBuchholz(), 1e-12);
        assertEquals(1.0, a.getSb(), 1e-12); // 1*1 + 0*1
        assertEquals(0.0, b.getSb(), 1e-12); // 2*0 + 0*1
        assertEquals(0.0, c.getSb(), 1e-12);
    }

    @Test
    @DisplayName("同分先比 Buchholz，再比 SB，最后比种子号")
    void rankingOrder() {
        // A 2 分；B、C 各 1 分：B 的 Buchholz 2（对手 A 2 + D 0），C 同样 2，SB 均 0，种子 C 更高（号小）
        SwissPlayer a = p(1, 1, 2);
        SwissPlayer b = p(2, 3, 1);
        SwissPlayer c = p(3, 2, 1);
        SwissPlayer d = p(4, 4, 0);
        a.getGames().add(new SwissPlayer.GameScore(2, 1));
        a.getGames().add(new SwissPlayer.GameScore(3, 1));
        b.getGames().add(new SwissPlayer.GameScore(1, 0));
        b.getGames().add(new SwissPlayer.GameScore(4, 1));
        c.getGames().add(new SwissPlayer.GameScore(1, 0));
        c.getGames().add(new SwissPlayer.GameScore(4, 1));
        d.getGames().add(new SwissPlayer.GameScore(2, 0));
        d.getGames().add(new SwissPlayer.GameScore(3, 0));

        List<SwissPlayer> sorted = TieBreaker.rank(new ArrayList<>(List.of(d, b, a, c)));
        assertEquals(List.of(1L, 3L, 2L, 4L),
                List.of(sorted.get(0).getPlayerId(), sorted.get(1).getPlayerId(),
                        sorted.get(2).getPlayerId(), sorted.get(3).getPlayerId()));
        // B 与 C 同分同 Buchholz 同 SB，种子 2 的 C 排在种子 3 的 B 前
        assertEquals(2.0, sorted.get(1).getBuchholz(), 1e-12);
        assertEquals(2.0, sorted.get(2).getBuchholz(), 1e-12);
    }
}
