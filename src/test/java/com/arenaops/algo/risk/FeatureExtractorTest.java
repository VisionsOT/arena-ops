package com.arenaops.algo.risk;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * FeatureExtractor：手算样例的 8 维特征与实现一致（±0.01）。
 * 样例固定 4 名同 MMR 桶玩家、每人 25 场，期望值由独立脚本按同一口径手算得到。
 */
class FeatureExtractorTest {

    private static List<PlayerBehavior> sample() {
        int[] accountDays = {10, 100, 300, 500};
        int[] reports = {0, 2, 8, 5};
        List<PlayerBehavior> players = new ArrayList<>();
        for (int pid = 1; pid <= 4; pid++) {
            List<BehaviorMatch> matches = new ArrayList<>();
            for (int i = 0; i < 25; i++) {
                int result;
                double accuracy;
                double apm;
                double eventCount;
                double deaths;
                double damage;
                if (pid == 1) {
                    accuracy = 30 + i;
                    apm = i % 2 == 0 ? 100 : 160;
                    eventCount = 60;
                    deaths = 5;
                    damage = 20000;
                    result = i < 5 ? 0 : 1;
                } else if (pid == 2) {
                    accuracy = 40 + (i % 5) * 2;
                    apm = i % 2 == 0 ? 100 : 140;
                    eventCount = 70;
                    deaths = 4;
                    damage = 25000;
                    result = i % 2;
                } else if (pid == 3) {
                    accuracy = 50;
                    apm = 100;
                    eventCount = 40;
                    deaths = 10;
                    damage = 10000;
                    result = i % 3 == 0 ? 1 : 0;
                } else {
                    accuracy = 60;
                    apm = i % 2 == 0 ? 100 : 200;
                    eventCount = 80;
                    deaths = 3;
                    damage = 30000;
                    result = 1;
                }
                matches.add(new BehaviorMatch(result, accuracy, apm, eventCount, deaths, damage));
            }
            players.add(new PlayerBehavior(pid, 1500.0, accountDays[pid - 1], reports[pid - 1], matches));
        }
        return players;
    }

    @Test
    @DisplayName("手算样例 8 维特征全部一致（±0.01）")
    void eightFeaturesMatchHandCalculation() {
        List<RiskFeatures> fs = FeatureExtractor.extractAll(sample());
        assertEquals(4, fs.size());

        RiskFeatures p1 = fs.get(0);
        assertEquals(-0.843125, p1.getHitRateZ(), 0.01);
        assertEquals(-0.224833, p1.getStabilityZ(), 0.01);
        assertEquals(1.000000, p1.getWinRateJump(), 0.01);
        assertEquals(8.000000, p1.getClutchLift(), 0.01);
        assertEquals(2.023500, p1.getClutchLiftZ(), 0.01);
        assertEquals(0.337250, p1.getEventEntropyZ(), 0.01);
        assertEquals(10.0, p1.getAccountDays(), 0.01);
        assertEquals(0.0, p1.getReportDensity(), 0.01);
        assertEquals(0.402106, p1.getEfficiencyZ(), 0.01);

        RiskFeatures p2 = fs.get(1);
        assertEquals(-0.505875, p2.getHitRateZ(), 0.01);
        assertEquals(0.224833, p2.getStabilityZ(), 0.01);
        assertEquals(0.100000, p2.getWinRateJump(), 0.01);
        assertEquals(4.000000, p2.getClutchLift(), 0.01);
        assertEquals(0.674500, p2.getClutchLiftZ(), 0.01);
        assertEquals(-0.337250, p2.getEventEntropyZ(), 0.01);
        assertEquals(100.0, p2.getAccountDays(), 0.01);
        assertEquals(0.080000, p2.getReportDensity(), 0.01);
        assertEquals(-0.402106, p2.getEfficiencyZ(), 0.01);

        RiskFeatures p3 = fs.get(2);
        assertEquals(0.505875, p3.getHitRateZ(), 0.01);
        assertEquals(1.124167, p3.getStabilityZ(), 0.01);
        assertEquals(-0.050000, p3.getWinRateJump(), 0.01);
        assertEquals(0.000000, p3.getClutchLift(), 0.01);
        assertEquals(-0.674500, p3.getClutchLiftZ(), 0.01);
        assertEquals(1.686250, p3.getEventEntropyZ(), 0.01);
        assertEquals(300.0, p3.getAccountDays(), 0.01);
        assertEquals(0.320000, p3.getReportDensity(), 0.01);
        assertEquals(6.807190, p3.getEfficiencyZ(), 0.01);

        RiskFeatures p4 = fs.get(3);
        assertEquals(2.192125, p4.getHitRateZ(), 0.01);
        assertEquals(-1.124167, p4.getStabilityZ(), 0.01);
        assertEquals(0.000000, p4.getWinRateJump(), 0.01);
        assertEquals(0.000000, p4.getClutchLift(), 0.01);
        assertEquals(-0.674500, p4.getClutchLiftZ(), 0.01);
        assertEquals(-1.011750, p4.getEventEntropyZ(), 0.01);
        assertEquals(500.0, p4.getAccountDays(), 0.01);
        assertEquals(0.200000, p4.getReportDensity(), 0.01);
        assertEquals(-0.946894, p4.getEfficiencyZ(), 0.01);
    }

    @Test
    @DisplayName("原始特征向量顺序与训练脚本 FEATURE_NAMES 一致")
    void rawVectorOrder() {
        RiskFeatures f = FeatureExtractor.extractAll(sample()).get(0);
        double[] x = f.toArray();
        assertEquals(8, x.length);
        assertEquals(f.getHitRateZ(), x[0], 0.0);
        assertEquals(f.getStabilityZ(), x[1], 0.0);
        assertEquals(f.getWinRateJump(), x[2], 0.0);
        assertEquals(f.getClutchLift(), x[3], 0.0);
        assertEquals(f.getEventEntropyZ(), x[4], 0.0);
        assertEquals(f.getAccountDays(), x[5], 0.0);
        assertEquals(f.getReportDensity(), x[6], 0.0);
        assertEquals(f.getEfficiencyZ(), x[7], 0.0);
    }
}
