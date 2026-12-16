package com.arenaops.algo.tournament;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 瑞士轮配对：按积分分组 → 组内回溯 → 组间浮动/合并修复。
 *
 * 硬约束：C2 不重复交手；C4 同一选手先后手差 ≤ 1（C5 连续同侧偏好自动满足）。
 * 软约束：C1 同分优先（相邻分组 + 向上浮动）。
 * 轮空：奇数人时给最低分且未轮空者（bye 记 1 分）。
 */
public final class SwissPairing {

    private SwissPairing() {
    }

    public static List<Pairing> pair(List<SwissPlayer> input) {
        if (input == null || input.isEmpty()) {
            return new ArrayList<>();
        }
        // 先按 tie-break 排序并计算 Buchholz / SB
        List<SwissPlayer> players = TieBreaker.rank(input);

        List<Pairing> result = new ArrayList<>();
        if (players.size() % 2 == 1) {
            SwissPlayer bye = chooseBye(players);
            result.add(new Pairing(bye.getPlayerId(), null, true));
            players.remove(bye);
        }
        if (players.isEmpty()) {
            return result;
        }

        // 按积分降序分组（players 已排序，用 LinkedHashMap 保留顺序）
        Map<Double, List<SwissPlayer>> byPoints = new LinkedHashMap<>();
        for (SwissPlayer p : players) {
            byPoints.computeIfAbsent(p.getPoints(), k -> new ArrayList<>()).add(p);
        }

        // 组间浮动：奇数小组把组内最后一名（分数最低）下浮到下一组
        List<List<SwissPlayer>> groups = new ArrayList<>();
        List<SwissPlayer> carry = new ArrayList<>();
        for (List<SwissPlayer> g : byPoints.values()) {
            List<SwissPlayer> current = new ArrayList<>(g);
            if (!carry.isEmpty()) {
                List<SwissPlayer> combined = new ArrayList<>(carry);
                combined.addAll(current);
                current = combined;
                carry = new ArrayList<>();
            }
            if (current.size() % 2 == 1) {
                carry.add(current.remove(current.size() - 1));
            }
            if (!current.isEmpty()) {
                groups.add(current);
            }
        }
        // 收尾保护：极端情况下仍有未配的浮动者，按轮空处理
        if (!carry.isEmpty()) {
            SwissPlayer bye = carry.remove(carry.size() - 1);
            result.add(new Pairing(bye.getPlayerId(), null, true));
            if (!carry.isEmpty()) {
                groups.add(carry);
            }
        }

        List<Pairing> pairings = pairGroups(groups);
        if (pairings == null) {
            // 组内回溯失败：退化为全局回溯（仍保持 C2/C4 硬约束）
            pairings = pairGroup(players);
        }
        if (pairings == null) {
            throw new IllegalStateException("本轮无可行配对");
        }
        result.addAll(pairings);
        return result;
    }

    private static SwissPlayer chooseBye(List<SwissPlayer> players) {
        SwissPlayer best = null;
        for (SwissPlayer p : players) {
            if (p.isHadBye()) {
                continue;
            }
            if (best == null || p.getPoints() < best.getPoints()
                    || (p.getPoints() == best.getPoints() && p.getSeed() > best.getSeed())) {
                best = p;
            }
        }
        if (best == null) {
            for (SwissPlayer p : players) {
                if (best == null || p.getPoints() < best.getPoints()
                        || (p.getPoints() == best.getPoints() && p.getSeed() > best.getSeed())) {
                    best = p;
                }
            }
        }
        return best;
    }

    private static List<Pairing> pairGroups(List<List<SwissPlayer>> groups) {
        List<Pairing> all = new ArrayList<>();
        int i = 0;
        while (i < groups.size()) {
            List<SwissPlayer> merged = new ArrayList<>(groups.get(i));
            List<Pairing> pg = pairGroup(merged);
            int next = i + 1;
            while (pg == null && next < groups.size()) {
                merged.addAll(groups.get(next));
                next++;
                pg = pairGroup(merged);
            }
            if (pg == null) {
                return null;
            }
            all.addAll(pg);
            i = next;
        }
        return all;
    }

    private static List<Pairing> pairGroup(List<SwissPlayer> group) {
        if (group.isEmpty()) {
            return new ArrayList<>();
        }
        if (group.size() % 2 == 1) {
            return null;
        }
        List<Node> nodes = new ArrayList<>(group.size());
        for (SwissPlayer p : group) {
            nodes.add(new Node(p));
        }
        boolean[] used = new boolean[nodes.size()];
        List<Pairing> cur = new ArrayList<>();
        if (backtrack(nodes, used, 0, cur)) {
            return cur;
        }
        return null;
    }

    private static boolean backtrack(List<Node> nodes, boolean[] used, int usedCount, List<Pairing> cur) {
        if (usedCount == nodes.size()) {
            return true;
        }
        int i = 0;
        while (i < nodes.size() && used[i]) {
            i++;
        }
        if (i >= nodes.size()) {
            return true;
        }
        Node a = nodes.get(i);
        for (int j = i + 1; j < nodes.size(); j++) {
            if (used[j]) {
                continue;
            }
            Node b = nodes.get(j);
            if (ConstraintChecker.hasPlayed(a.player, b.player)) {
                continue;
            }
            SideChoice sc = chooseSides(a, b);
            if (sc == null) {
                continue;
            }
            int prevLastA = a.lastSide;
            int prevLastB = b.lastSide;
            a.sideBalance += sc.aSide;
            a.lastSide = sc.aSide;
            b.sideBalance += sc.bSide;
            b.lastSide = sc.bSide;
            used[i] = true;
            used[j] = true;
            // playerA 必须是先手方（side = +1），与最终落库语义一致
            long pa = sc.aSide == 1 ? a.player.getPlayerId() : b.player.getPlayerId();
            long pb = sc.aSide == 1 ? b.player.getPlayerId() : a.player.getPlayerId();
            cur.add(new Pairing(pa, pb, false));
            if (backtrack(nodes, used, usedCount + 2, cur)) {
                return true;
            }
            cur.remove(cur.size() - 1);
            used[i] = false;
            used[j] = false;
            a.sideBalance -= sc.aSide;
            a.lastSide = prevLastA;
            b.sideBalance -= sc.bSide;
            b.lastSide = prevLastB;
        }
        return false;
    }

    /** 选择 A/B 先后手：C4 硬约束；优先让双方都不连续同侧（C5）。 */
    private static SideChoice chooseSides(Node a, Node b) {
        int[] deltas = {1, -1};
        SideChoice best = null;
        int bestScore = Integer.MIN_VALUE;
        for (int da : deltas) {
            int db = -da;
            if (Math.abs(a.sideBalance + da) > 1 || Math.abs(b.sideBalance + db) > 1) {
                continue;
            }
            int score = (a.lastSide != da ? 1 : 0) + (b.lastSide != db ? 1 : 0);
            // 平稳优先：尽量回到 0
            score -= Math.abs(a.sideBalance + da) + Math.abs(b.sideBalance + db);
            if (best == null || score > bestScore) {
                best = new SideChoice(da, db);
                bestScore = score;
            }
        }
        return best;
    }

    private static final class Node {
        final SwissPlayer player;
        int sideBalance;
        int lastSide;

        Node(SwissPlayer player) {
            this.player = player;
            this.sideBalance = player.getSideBalance();
            this.lastSide = player.getLastSide();
        }
    }

    private static final class SideChoice {
        final int aSide;
        final int bSide;

        SideChoice(int aSide, int bSide) {
            this.aSide = aSide;
            this.bSide = bSide;
        }
    }
}
