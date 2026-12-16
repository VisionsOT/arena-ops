package com.arenaops.algo.matching;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * ε-greedy 混合匹配器（本项目提出并验证的折中方案）
 * ==========================================
 * 动机来自 E1 实验的实测结论：
 *   - 纯随机匹配：同局实力离散大（质量差），但评分收敛快（对局信息量大）；
 *   - 纯最近邻匹配：对局公平，但"强者互打、菜鸟互打"，评分方差长期不收敛（mae 更差）。
 * 因此以 ε 概率做随机探索、1-ε 概率做最近邻利用：
 *   90% 按评分最近邻凑局，10% 随机凑局。
 *
 * 这个参数不是拍脑袋：E1 会扫描 ε ∈ {0, 0.05, 0.1, 0.2, 0.5, 1.0} 给出曲线。
 */
public class HybridMatcher implements Matcher {

    private final Random rng;
    private final double epsilon;
    private final double sigmaPenalty;

    public HybridMatcher(long seed, double epsilon) {
        this.rng = new Random(seed);
        this.epsilon = Math.max(0, Math.min(1, epsilon));
        // 与 EloNearestMatcher 完全一致的度量：ε=0 时两者结果应逐位相同（可用来验证实现正确性）
        this.sigmaPenalty = 0.0;
    }

    @Override
    public String name() {
        return "HYBRID_" + (int) Math.round(epsilon * 100);
    }

    @Override
    public List<Rating> select(List<Rating> pool, int size) {
        if (rng.nextDouble() < epsilon) {
            List<Rating> copy = new ArrayList<>(pool);
            java.util.Collections.shuffle(copy, rng);
            return new ArrayList<>(copy.subList(0, Math.min(size, copy.size())));
        }
        Rating anchor = pool.get(rng.nextInt(pool.size()));
        List<Rating> sorted = new ArrayList<>(pool);
        sorted.sort(Comparator.comparingDouble(r -> distance(anchor, r)));
        return new ArrayList<>(sorted.subList(0, Math.min(size, sorted.size())));
    }

    private double distance(Rating anchor, Rating other) {
        double muDiff = Math.abs(anchor.getMu() - other.getMu());
        double sigmaDiff = Math.abs(anchor.getSigma() - other.getSigma());
        return muDiff + sigmaPenalty * sigmaDiff;
    }
}
