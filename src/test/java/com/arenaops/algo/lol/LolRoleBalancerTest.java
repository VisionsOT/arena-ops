package com.arenaops.algo.lol;

import com.arenaops.algo.matching.Rating;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LolRoleBalancerTest {

    @Test
    void tenPlayersTwoPerRoleSplitsOneRoleEachTeam() {
        String[] roleSeq = {"TOP", "TOP", "JUNGLE", "JUNGLE", "MID", "MID",
                "ADC", "ADC", "SUPPORT", "SUPPORT"};
        double[] mus = {2000, 1900, 1800, 1700, 1600, 1500, 1400, 1300, 1200, 1100};
        List<Rating> players = new ArrayList<>();
        Map<Long, String> roles = new HashMap<>();
        for (int i = 0; i < 10; i++) {
            players.add(new Rating(i + 1, mus[i], 100, 0));
            roles.put((long) (i + 1), roleSeq[i]);
        }

        List<List<Rating>> teams = LolRoleBalancer.split(players, roles);
        assertEquals(5, teams.get(0).size());
        assertEquals(5, teams.get(1).size());
        for (List<Rating> team : teams) {
            for (String role : new String[]{"TOP", "JUNGLE", "MID", "ADC", "SUPPORT"}) {
                long count = team.stream()
                        .filter(r -> role.equals(roles.get(r.getPlayerId())))
                        .count();
                assertEquals(1, count, "每个位置两队各一套：" + role);
            }
        }
        // 每位置两人相差 100：总和 15500，目标 7750 不可达，最优差 100（与通用目标同口径）
        double gap = Math.abs(sumMu(teams.get(0)) - sumMu(teams.get(1)));
        assertEquals(100.0, gap, 1e-6);
    }

    @Test
    void unevenAndMissingRolesStillKeepPerRoleDiffAtMostOne() {
        String[] roleSeq = {"TOP", "TOP", "TOP", "JUNGLE", "MID", "MID",
                "ADC", "ADC", "SUPPORT", "SUPPORT"};
        List<Rating> players = new ArrayList<>();
        Map<Long, String> roles = new HashMap<>();
        for (int i = 0; i < 10; i++) {
            players.add(new Rating(i + 1, 1000 + i * 100, 100, 0));
            if (i != 9) {
                roles.put((long) (i + 1), roleSeq[i]); // 9 号缺位置 -> UNKNOWN
            }
        }
        List<List<Rating>> teams = LolRoleBalancer.split(players, roles);
        assertEquals(5, teams.get(0).size());
        assertEquals(5, teams.get(1).size());
        for (String role : new String[]{"TOP", "JUNGLE", "MID", "ADC", "SUPPORT", LolRoleBalancer.ROLE_UNKNOWN}) {
            long a = teams.get(0).stream().filter(r -> role.equals(LolRoleBalancer.roleOf(r.getPlayerId(), roles))).count();
            long b = teams.get(1).stream().filter(r -> role.equals(LolRoleBalancer.roleOf(r.getPlayerId(), roles))).count();
            assertTrue(Math.abs(a - b) <= 1, role + " 两队人数差应 <=1");
        }
    }

    @Test
    void deterministicAndOddRejected() {
        List<Rating> players = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            players.add(new Rating(i + 1, 1000 + i * 50, 80, 0));
        }
        List<List<Rating>> first = LolRoleBalancer.split(players, null);
        List<List<Rating>> second = LolRoleBalancer.split(players, null);
        assertEquals(ids(first.get(0)), ids(second.get(0)));
        assertEquals(ids(first.get(1)), ids(second.get(1)));
        assertEquals(5, first.get(0).size());

        List<Rating> odd = new ArrayList<>(players.subList(0, 9));
        assertThrows(IllegalArgumentException.class, () -> LolRoleBalancer.split(odd, null));
    }

    private double sumMu(List<Rating> team) {
        double sum = 0;
        for (Rating r : team) {
            sum += r.getMu();
        }
        return sum;
    }

    private List<Long> ids(List<Rating> team) {
        List<Long> out = new ArrayList<>();
        for (Rating r : team) {
            out.add(r.getPlayerId());
        }
        return out;
    }
}
