package com.arenaops.algo.matching;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 队伍划分：同一批候选玩家怎么分成两队。
 *
 * SNAKE      ：按评分降序蛇形分配（业界常用近似解，作为对照）
 * ENUM_OPT   ：枚举全部划分，取全局最优（n ≤ 12 时 C(n,n/2)/2 ≤ 462，代价可忽略）
 *
 * 目标：先最小化两队 μ 之和的差；平局时最小化两队 σ² 之和（更"稳"的一方先）。
 */
public final class TeamDivider {

    public enum Mode {
        SNAKE, ENUM_OPT
    }

    private TeamDivider() {
    }

    public static List<List<Rating>> split(List<Rating> players, Mode mode) {
        if (players.size() % 2 != 0) {
            throw new IllegalArgumentException("队伍划分要求偶数人数");
        }
        return mode == Mode.SNAKE ? snake(players) : enumOptimal(players);
    }

    /** 蛇形：1,4,5,8 → A；2,3,6,7 → B（相邻强弱交错，近似平衡） */
    public static List<List<Rating>> snake(List<Rating> players) {
        List<Rating> sorted = new ArrayList<>(players);
        sorted.sort(Comparator.comparingDouble(Rating::getMu).reversed());
        List<Rating> a = new ArrayList<>();
        List<Rating> b = new ArrayList<>();
        for (int i = 0; i < sorted.size(); i++) {
            (i % 4 == 0 || i % 4 == 3 ? a : b).add(sorted.get(i));
        }
        return List.of(a, b);
    }

    /** 枚举最优：覆盖全部合法划分，比较器全序 → 输出即全局最优 */
    public static List<List<Rating>> enumOptimal(List<Rating> players) {
        int n = players.size();
        if (n > 12) {
            // 人数过多时退化为蛇形，避免组合爆炸（业务上单局不会超过 12 人）
            return snake(players);
        }
        int half = n / 2;
        int full = (1 << n) - 1;
        double bestGap = Double.MAX_VALUE;
        double bestVar = Double.MAX_VALUE;
        int bestMask = 0;

        for (int mask = 0; mask <= full; mask++) {
            if (Integer.bitCount(mask) != half) {
                continue;
            }
            int other = full ^ mask;
            // 去对称：只考虑 mask < other 的划分
            if (mask > other) {
                continue;
            }
            double muA = 0, muB = 0, varA = 0, varB = 0;
            for (int i = 0; i < n; i++) {
                Rating r = players.get(i);
                if ((mask & (1 << i)) != 0) {
                    muA += r.getMu();
                    varA += r.getSigma() * r.getSigma();
                } else {
                    muB += r.getMu();
                    varB += r.getSigma() * r.getSigma();
                }
            }
            double gap = Math.abs(muA - muB);
            double varSum = varA + varB;
            if (gap < bestGap - 1e-9 || (Math.abs(gap - bestGap) < 1e-9 && varSum < bestVar)) {
                bestGap = gap;
                bestVar = varSum;
                bestMask = mask;
            }
        }

        List<Rating> a = new ArrayList<>();
        List<Rating> b = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            ((bestMask & (1 << i)) != 0 ? a : b).add(players.get(i));
        }
        return List.of(a, b);
    }
}
