package com.arenaops.algo.lol;

import com.arenaops.algo.matching.Rating;
import com.arenaops.algo.matching.TeamDivider;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * LoL 位置平衡分队（LOL_ROLE_BALANCE）。
 *
 * 在通用分队（仅最小化两队 MMR 差）基础上增加位置约束：
 * 对每个位置（TOP/JUNGLE/MID/ADC/SUPPORT，未知位置归入 UNKNOWN），
 * 两队该位置人数差不超过 1；10 人且每个位置 2 人时即“两队各一套位置”。
 * 约束满足后仍先最小化两队 μ 之和差，平局再最小化 ∑σ²，与通用分队口径一致。
 *
 * 不修改通用 algo/matching 的 TeamDivider 行为；本类只作为额外策略被实验模拟注入。
 */
public final class LolRoleBalancer {

    public static final String ROLE_UNKNOWN = "UNKNOWN";

    private LolRoleBalancer() {
    }

    /**
     * @param players     匹配器选出的玩家（通常 10 人，偶数）
     * @param roleByPlayer playerId -> role_name（缺失/空归入 UNKNOWN）
     */
    public static List<List<Rating>> split(List<Rating> players, Map<Long, String> roleByPlayer) {
        if (players == null || players.size() % 2 != 0) {
            throw new IllegalArgumentException("位置平衡分队要求偶数人数");
        }
        int n = players.size();
        if (n == 0) {
            return List.of(new ArrayList<>(), new ArrayList<>());
        }
        if (n > 12) {
            // 人数超出枚举范围时退化为通用枚举最优（保证性能；正常单局不会超过 12 人）
            return TeamDivider.enumOptimal(players);
        }

        final String[] roles = new String[n];
        final Map<String, Integer> roleIndex = new HashMap<>();
        for (int i = 0; i < n; i++) {
            String role = roleOf(players.get(i).getPlayerId(), roleByPlayer);
            roles[i] = role;
            if (!roleIndex.containsKey(role)) {
                roleIndex.put(role, roleIndex.size());
            }
        }
        final int roleCount = roleIndex.size();
        final int[] playerRole = new int[n];
        for (int i = 0; i < n; i++) {
            playerRole[i] = roleIndex.get(roles[i]);
        }

        int half = n / 2;
        int full = (1 << n) - 1;
        double bestGap = Double.MAX_VALUE;
        double bestVar = Double.MAX_VALUE;
        int bestMask = 0;
        boolean found = false;

        for (int mask = 0; mask <= full; mask++) {
            if (Integer.bitCount(mask) != half) {
                continue;
            }
            int other = full ^ mask;
            if (mask > other) {
                continue;
            }
            int[] countA = new int[roleCount];
            int[] countB = new int[roleCount];
            double muA = 0, muB = 0, varA = 0, varB = 0;
            for (int i = 0; i < n; i++) {
                Rating r = players.get(i);
                if ((mask & (1 << i)) != 0) {
                    countA[playerRole[i]]++;
                    muA += r.getMu();
                    varA += r.getSigma() * r.getSigma();
                } else {
                    countB[playerRole[i]]++;
                    muB += r.getMu();
                    varB += r.getSigma() * r.getSigma();
                }
            }
            boolean roleOk = true;
            for (int k = 0; k < roleCount; k++) {
                if (Math.abs(countA[k] - countB[k]) > 1) {
                    roleOk = false;
                    break;
                }
            }
            if (!roleOk) {
                continue;
            }
            double gap = Math.abs(muA - muB);
            double varSum = varA + varB;
            if (!found || gap < bestGap - 1e-9
                    || (Math.abs(gap - bestGap) <= 1e-9 && varSum < bestVar - 1e-9)) {
                bestGap = gap;
                bestVar = varSum;
                bestMask = mask;
                found = true;
            }
        }
        if (!found) {
            // 偶数人数下按位置人数差 ≤1 必然存在可行划分；理论上不会走到这里
            return TeamDivider.enumOptimal(players);
        }

        List<Rating> a = new ArrayList<>();
        List<Rating> b = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            ((bestMask & (1 << i)) != 0 ? a : b).add(players.get(i));
        }
        return List.of(a, b);
    }

    public static String roleOf(long playerId, Map<Long, String> roleByPlayer) {
        String role = roleByPlayer == null ? null : roleByPlayer.get(playerId);
        if (role == null || role.trim().isEmpty()) {
            return ROLE_UNKNOWN;
        }
        return role.trim().toUpperCase();
    }
}
