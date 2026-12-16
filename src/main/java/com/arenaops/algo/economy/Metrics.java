package com.arenaops.algo.economy;

import java.util.Arrays;

/**
 * 经济指标计算（纯算法，可单测）。
 *   Gini   = Σ_i Σ_j |M_i - M_j| / (2 n² S̄)（有序数组 O(n log n) 实现，等价）
 *   p99    = 前 1% 玩家存量 / 总存量
 *   inflation = (S(30) - S(0)) / S(0) * 100
 *   turnover  = 日均消耗 / 日均存量
 */
public final class Metrics {

    private Metrics() {
    }

    public static double gini(double[] stocks) {
        if (stocks == null || stocks.length == 0) {
            return 0.0;
        }
        int n = stocks.length;
        double[] a = stocks.clone();
        Arrays.sort(a);
        double sum = 0.0;
        double weighted = 0.0;
        for (int i = 0; i < n; i++) {
            double v = Math.max(0.0, a[i]);
            sum += v;
            weighted += (i + 1.0) * v;
        }
        if (sum <= 1e-12) {
            return 0.0;
        }
        return (2.0 * weighted) / (n * sum) - (n + 1.0) / n;
    }

    public static double p99Share(double[] stocks) {
        if (stocks == null || stocks.length == 0) {
            return 0.0;
        }
        int n = stocks.length;
        double[] a = stocks.clone();
        Arrays.sort(a);
        double total = 0.0;
        for (double v : a) {
            total += Math.max(0.0, v);
        }
        if (total <= 1e-12) {
            return 0.0;
        }
        int top = Math.max(1, (int) Math.ceil(n * 0.01));
        double sum = 0.0;
        for (int i = n - top; i < n; i++) {
            sum += Math.max(0.0, a[i]);
        }
        return sum / total;
    }

    public static double inflation(double start, double end) {
        if (Math.abs(start) < 1e-12) {
            return 0.0;
        }
        return (end - start) / start * 100.0;
    }

    public static double turnover(double[] dailyOutflow, double[] dailyStock) {
        if (dailyOutflow == null || dailyStock == null || dailyStock.length == 0) {
            return 0.0;
        }
        double out = 0.0;
        double stock = 0.0;
        for (int i = 0; i < dailyStock.length; i++) {
            out += dailyOutflow[i];
            stock += dailyStock[i];
        }
        if (stock <= 1e-12) {
            return 0.0;
        }
        return out / stock;
    }

    /** 分位数（线性插值，p ∈ [0,1]） */
    public static double quantile(double[] values, double p) {
        if (values == null || values.length == 0) {
            return 0.0;
        }
        double[] a = values.clone();
        Arrays.sort(a);
        if (a.length == 1) {
            return a[0];
        }
        double pos = (a.length - 1) * Math.max(0.0, Math.min(1.0, p));
        int lo = (int) Math.floor(pos);
        int hi = (int) Math.ceil(pos);
        if (lo == hi) {
            return a[lo];
        }
        double w = pos - lo;
        return a[lo] * (1 - w) + a[hi] * w;
    }

    public static double mean(double[] values) {
        if (values == null || values.length == 0) {
            return 0.0;
        }
        double s = 0.0;
        for (double v : values) {
            s += v;
        }
        return s / values.length;
    }
}
