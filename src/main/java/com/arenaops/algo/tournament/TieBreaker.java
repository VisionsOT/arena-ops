package com.arenaops.algo.tournament;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 破同分：Buchholz = Σ 对手积分；Sonneborn-Berger = Σ(对手积分 × 本人该局得分)。
 * 排序键：积分 ↓ → Buchholz ↓ → SB ↓ → 种子号 ↑。
 */
public final class TieBreaker {

    private TieBreaker() {
    }

    /** 计算 Buchholz / SB 并原地写回选手对象。 */
    public static void compute(List<SwissPlayer> players) {
        Map<Long, Double> points = new HashMap<>();
        for (SwissPlayer p : players) {
            points.put(p.getPlayerId(), p.getPoints());
        }
        for (SwissPlayer p : players) {
            double buchholz = 0.0;
            double sb = 0.0;
            for (SwissPlayer.GameScore g : p.getGames()) {
                double oppPoints = points.getOrDefault(g.getOpponentId(), 0.0);
                buchholz += oppPoints;
                sb += oppPoints * g.getScore();
            }
            p.setBuchholz(buchholz);
            p.setSb(sb);
        }
    }

    /** 计算并返回按名次排序的新列表（不修改入参顺序）。 */
    public static List<SwissPlayer> rank(List<SwissPlayer> players) {
        compute(players);
        List<SwissPlayer> sorted = new java.util.ArrayList<>(players);
        sorted.sort(Comparator
                .comparingDouble(SwissPlayer::getPoints).reversed()
                .thenComparing(Comparator.comparingDouble(SwissPlayer::getBuchholz).reversed())
                .thenComparing(Comparator.comparingDouble(SwissPlayer::getSb).reversed())
                .thenComparingInt(SwissPlayer::getSeed));
        return sorted;
    }
}
