package com.arenaops.algo.risk;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * RiskScorer：加权和与 Python 训练脚本一致；规则基线、逻辑回归推理、归一化边界。
 */
class RiskScorerTest {

    private static List<ScoreRule> seedRules() {
        List<ScoreRule> rules = new ArrayList<>();
        rules.add(new ScoreRule("F1", 20, 3.0, 100, true));
        rules.add(new ScoreRule("F2", 10, null, 100, true));
        rules.add(new ScoreRule("F3", 15, 0.25, 100, true));
        rules.add(new ScoreRule("F4", 15, 0.15, 100, true));
        rules.add(new ScoreRule("F5", 8, 1.2, 100, true));
        rules.add(new ScoreRule("F6", 10, null, 100, true));
        rules.add(new ScoreRule("F7", 12, 0.15, 100, true));
        rules.add(new ScoreRule("F8", 10, null, 100, true));
        return rules;
    }

    private static RiskFeatures features(double f1, double f2, double f3, double f4, double f4z,
                                         double f5, double f6, double f7, double f8) {
        RiskFeatures f = new RiskFeatures();
        f.setHitRateZ(f1);
        f.setStabilityZ(f2);
        f.setWinRateJump(f3);
        f.setClutchLift(f4);
        f.setClutchLiftZ(f4z);
        f.setEventEntropyZ(f5);
        f.setAccountDays(f6);
        f.setReportDensity(f7);
        f.setEfficiencyZ(f8);
        return f;
    }

    private static RiskFeatures p1() {
        return features(-0.843125, -0.224833, 1.0, 8.0, 2.0235, 0.33725, 10, 0.0, 0.402106);
    }

    private static RiskFeatures p2() {
        return features(-0.505875, 0.224833, 0.1, 4.0, 0.6745, -0.33725, 100, 0.08, -0.402106);
    }

    private static RiskFeatures p3() {
        return features(0.505875, 1.124167, -0.05, 0.0, -0.6745, 1.68625, 300, 0.32, 6.80719);
    }

    private static RiskFeatures p4() {
        return features(2.192125, -1.124167, 0.0, 0.0, -0.6745, -1.01175, 500, 0.2, -0.946894);
    }

    @Test
    @DisplayName("加权分与 Python 训练脚本一致（±0.001），贡献项之和等于总分")
    void weightedScoreMatchesPython() {
        List<ScoreRule> rules = seedRules();
        assertEquals(58.7451, RiskScorer.weightedScore(p1(), rules), 0.001);
        assertEquals(52.1457, RiskScorer.weightedScore(p2(), rules), 0.001);
        assertEquals(58.2392, RiskScorer.weightedScore(p3(), rules), 0.001);
        assertEquals(51.6150, RiskScorer.weightedScore(p4(), rules), 0.001);

        Map<String, Double> contrib = RiskScorer.weightedContributions(p1(), rules);
        double sum = contrib.values().stream().mapToDouble(Double::doubleValue).sum();
        assertEquals(RiskScorer.weightedScore(p1(), rules), sum, 1e-9);
        assertEquals("F3", RiskScorer.topRule(contrib));
        assertEquals(15.0, contrib.get("F3"), 1e-9);
    }

    @Test
    @DisplayName("规则基线：f1>3 或 (f3>0.25 且 账号<30 天) 才 FLAG")
    void ruleBaseline() {
        List<ScoreRule> rules = seedRules();
        assertTrue(RiskScorer.ruleFlag(p1(), rules)); // f3=1.0 且 账号 10 天
        assertFalse(RiskScorer.ruleFlag(p2(), rules));
        assertFalse(RiskScorer.ruleFlag(p4(), rules));
        RiskFeatures highHit = features(3.2, 0, 0, 0, 0, 0, 500, 0, 0);
        assertTrue(RiskScorer.ruleFlag(highHit, rules));
        RiskFeatures jumpOld = features(0, 0, 0.5, 0, 0, 0, 500, 0, 0);
        assertFalse(RiskScorer.ruleFlag(jumpOld, rules));
    }

    @Test
    @DisplayName("逻辑回归推理与 Python 导出的 risk_model.json 一致（±0.001）")
    void logisticMatchesExportedModel() throws Exception {
        LogisticModel model;
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("risk_model.json")) {
            assertNotNull(in, "classpath 缺少 risk_model.json");
            model = new ObjectMapper().readValue(in, LogisticModel.class);
        }
        RiskFeatures f = features(3.0, 2.0, 0.1, 8.0, 0.0, 1.0, 100.0, 0.05, 1.5);
        assertEquals(57.2564, RiskScorer.logisticScore(f, model), 0.001);
        double prob = RiskScorer.logisticProbability(f, model);
        assertTrue(prob > 0.0 && prob < 1.0);
    }

    @Test
    @DisplayName("归一化边界：中位=50、高分封顶 100、新号/举报密度触顶")
    void normalizationBoundaries() {
        assertEquals(50.0, RiskScorer.zCenter(0), 1e-12);
        assertEquals(100.0, RiskScorer.zCenter(100), 1e-12);
        assertEquals(0.0, RiskScorer.zCenter(-100), 1e-12);
        assertEquals(100.0, RiskScorer.normAccountDays(10), 1e-12);
        assertEquals(0.0, RiskScorer.normAccountDays(30), 1e-12);
        assertEquals(100.0, RiskScorer.normReportDensity(0.08), 1e-12);
        assertEquals(50.0, RiskScorer.normWinJump(0), 1e-12);
        assertEquals(100.0, RiskScorer.normalizeFeature("F7", features(0, 0, 0, 0, 0, 0, 100, 1.0, 0)), 1e-12);
        assertEquals(0.0, RiskScorer.normalizeFeature("UNKNOWN", p1()), 1e-12);
    }

    @Test
    @DisplayName("权重与 scoreCap 生效；停用规则不计分")
    void weightAndCap() {
        List<ScoreRule> onlyF7 = Arrays.asList(new ScoreRule("F7", 12, 0.15, 50, true));
        // 举报密度 0.08 → norm=100，但 scoreCap=50 → 12*50/100 = 6
        RiskFeatures dense = features(0, 0, 0, 0, 0, 0, 100, 0.08, 0);
        assertEquals(6.0, RiskScorer.weightedScore(dense, onlyF7), 1e-9);
        List<ScoreRule> disabled = Arrays.asList(new ScoreRule("F7", 12, 0.15, 50, false));
        assertEquals(0.0, RiskScorer.weightedScore(dense, disabled), 1e-9);
    }
}
