package com.arenaops.algo.matching;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 可复现性守护：同 seed + 同参数 → 结果逐位一致；E1 指标必须齐全。
 */
class SimulationRepeatableTest {

    private static List<SimPlayer> buildPlayers() {
        List<SimPlayer> list = new ArrayList<>();
        for (int i = 0; i < 60; i++) {
            double trueMu = 1000.0 + i * 17.0;
            double observed = trueMu + ((i * 37) % 301 - 150);
            list.add(new SimPlayer(i + 1, observed, 200.0, i % 25, trueMu));
        }
        return list;
    }

    private static SimulationResult run(long seed) {
        return MatchSimulator.run(buildPlayers(), new EloModel(),
                new EloNearestMatcher(seed), TeamDivider.Mode.ENUM_OPT, 200, seed);
    }

    @Test
    @DisplayName("同 seed 同参数两次运行逐位一致（忽略耗时字段）")
    void sameSeedSameResult() {
        SimulationResult r1 = run(20260101L);
        SimulationResult r2 = run(20260101L);
        Map<String, Double> m1 = r1.toMetrics();
        Map<String, Double> m2 = r2.toMetrics();
        m1.remove("duration_ms");
        m2.remove("duration_ms");
        assertEquals(m1, m2);
        assertEquals(r1.getQualityMean(), r2.getQualityMean(), 0.0);
        assertEquals(r1.getMae(), r2.getMae(), 0.0);
        assertEquals(r1.getPoolSd(), r2.getPoolSd(), 0.0);
        assertEquals(r1.getTrueGapMean(), r2.getTrueGapMean(), 0.0);
    }

    @Test
    @DisplayName("不同 seed 结果不同（随机确实被使用）")
    void differentSeedDifferentResult() {
        SimulationResult r1 = run(20260101L);
        SimulationResult r2 = run(20260102L);
        assertNotEquals(r1.getQualityMean(), r2.getQualityMean());
    }

    @Test
    @DisplayName("E1 指标必须同时包含 quality_mean/pool_gap/true_gap/stomp_pct/mae")
    void requiredMetricsPresent() {
        Map<String, Double> m = run(20260101L).toMetrics();
        for (String key : new String[]{"quality_mean", "pool_gap", "true_gap", "stomp_pct", "mae"}) {
            assertTrue(m.containsKey(key), "缺少指标: " + key);
            assertTrue(m.get(key) != null, "指标为空: " + key);
        }
        assertEquals(200.0, m.get("matches"), 0.0);
    }
}
