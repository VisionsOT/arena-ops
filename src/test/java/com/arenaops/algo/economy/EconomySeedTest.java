package com.arenaops.algo.economy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 可复现性守护：同 seed 同参数 → 逐行相等；不同 seed → 不同。
 */
class EconomySeedTest {

    private static EconomyParams params(long seed) {
        EconomyParams p = new EconomyParams();
        p.setDays(5);
        p.setRuns(3);
        p.setSeed(seed);
        p.setPlayerCount(20);
        p.setDropRate(1.0);
        p.setSinkScale(1.0);
        return p;
    }

    private static void assertSameResult(EconomySimResult a, EconomySimResult b) {
        assertEquals(a.getDaily().size(), b.getDaily().size());
        List<EconomySimResult.DailyPoint> da = a.getDaily();
        List<EconomySimResult.DailyPoint> db = b.getDaily();
        for (int i = 0; i < da.size(); i++) {
            EconomySimResult.DailyPoint x = da.get(i);
            EconomySimResult.DailyPoint y = db.get(i);
            assertEquals(x.getDayNo(), y.getDayNo());
            assertEquals(x.getStockP05(), y.getStockP05(), 0.0);
            assertEquals(x.getStockP50(), y.getStockP50(), 0.0);
            assertEquals(x.getStockP95(), y.getStockP95(), 0.0);
            assertEquals(x.getInflow(), y.getInflow(), 0.0);
            assertEquals(x.getOutflow(), y.getOutflow(), 0.0);
            assertEquals(x.getGini(), y.getGini(), 0.0);
            assertEquals(x.getP99Share(), y.getP99Share(), 0.0);
        }
        assertEquals(a.getInflationRate(), b.getInflationRate(), 0.0);
        assertEquals(a.getGini(), b.getGini(), 0.0);
        assertEquals(a.getP99Share(), b.getP99Share(), 0.0);
        assertEquals(a.getTurnover(), b.getTurnover(), 0.0);
        assertEquals(a.getWarnFlag(), b.getWarnFlag());
    }

    @Test
    @DisplayName("同 seed 两次运行输出逐行相等")
    void sameSeedSameRows() {
        EconomySimResult r1 = MonteCarloRunner.run(params(20260101L));
        EconomySimResult r2 = MonteCarloRunner.run(params(20260101L));
        assertSameResult(r1, r2);
    }

    @Test
    @DisplayName("不同 seed 结果不同")
    void differentSeedDifferent() {
        EconomySimResult r1 = MonteCarloRunner.run(params(20260101L));
        EconomySimResult r2 = MonteCarloRunner.run(params(20260102L));
        assertNotEquals(r1.getInflationRate(), r2.getInflationRate());
        assertNotEquals(r1.getDaily().get(0).getStockP50(), r2.getDaily().get(0).getStockP50());
    }

    @Test
    @DisplayName("日结果数量、汇总指标与预警标记")
    void structureAndWarnings() {
        EconomySimResult r = MonteCarloRunner.run(params(20260101L));
        assertEquals(5, r.getDaily().size());
        assertEquals(1, r.getDaily().get(0).getDayNo());
        assertEquals(5, r.getDaily().get(4).getDayNo());
        assertNotNull(r.getWarnFlag());
        // 初始均值 2000、收入远大于消耗 → 必定触发通胀预警
        assertEquals("INFLATION", r.getWarnFlag());
        assertEquals(true, r.getInflationRate() > 0.0);
    }

    @Test
    @DisplayName("调参：tuned（drop 0.8 / sink 1.1）通胀低于 baseline")
    void tunedHasLowerInflation() {
        EconomyParams base = params(20260101L);
        EconomyParams tuned = params(20260101L);
        tuned.setDropRate(0.8);
        tuned.setSinkScale(1.1);
        EconomySimResult rb = MonteCarloRunner.run(base);
        EconomySimResult rt = MonteCarloRunner.run(tuned);
        assertEquals(true, rt.getInflationRate() < rb.getInflationRate());
    }
}
