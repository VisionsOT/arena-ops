package com.arenaops.algo.economy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Gini / p99 / 分位数 / 通胀口径。
 */
class GiniTest {

    private static double bruteGini(double[] x) {
        int n = x.length;
        double sum = 0;
        for (double v : x) {
            sum += v;
        }
        if (sum == 0) {
            return 0;
        }
        double diff = 0;
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                diff += Math.abs(x[i] - x[j]);
            }
        }
        return diff / (2.0 * n * n * (sum / n));
    }

    @Test
    @DisplayName("均匀分布 Gini=0")
    void uniformGiniZero() {
        double[] x = {100, 100, 100, 100, 100};
        assertEquals(0.0, Metrics.gini(x), 1e-12);
    }

    @Test
    @DisplayName("一人独占：Gini = (n-1)/n，趋于 1")
    void oneDominates() {
        double[] x = {0, 0, 0, 0, 100};
        assertEquals(0.8, Metrics.gini(x), 1e-12);
        assertTrue(Metrics.gini(new double[]{0, 0, 0, 0, 0, 0, 0, 0, 0, 100}) > 0.89);
    }

    @Test
    @DisplayName("有序公式与 O(n²) 暴力公式一致")
    void giniEqualsBruteForce() {
        double[][] samples = {
                {1, 2, 3, 4, 5},
                {10, 20, 300, 4000, 0},
                {0, 0, 1, 1, 1, 1, 1},
                {5.5, 2.2, 9.9, 3.3, 7.7, 1.1}
        };
        for (double[] s : samples) {
            assertEquals(bruteGini(s), Metrics.gini(s), 1e-9);
        }
    }

    @Test
    @DisplayName("前 1% 集中度：最大 1 人占比")
    void p99Share() {
        double[] x = new double[100];
        for (int i = 1; i <= 100; i++) {
            x[i - 1] = i;
        }
        double expected = 100.0 / 5050.0;
        assertEquals(expected, Metrics.p99Share(x), 1e-12);
    }

    @Test
    @DisplayName("分位数与通胀/周转率口径")
    void quantileAndInflation() {
        double[] x = {1, 2, 3, 4, 5};
        assertEquals(1.0, Metrics.quantile(x, 0.0), 1e-12);
        assertEquals(5.0, Metrics.quantile(x, 1.0), 1e-12);
        assertEquals(3.0, Metrics.quantile(x, 0.5), 1e-12);
        assertEquals(2.0, Metrics.quantile(x, 0.25), 1e-12);
        assertEquals(25.0, Metrics.inflation(1000, 1250), 1e-12);
        assertEquals(0.0, Metrics.inflation(0, 100), 1e-12);
        assertEquals(0.5, Metrics.turnover(new double[]{10, 10}, new double[]{20, 20}), 1e-12);
    }
}
