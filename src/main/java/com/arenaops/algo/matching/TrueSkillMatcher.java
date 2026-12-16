package com.arenaops.algo.matching;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * 对照组 C：以随机玩家为锚点，按 (μ 差 + 不确定度差惩罚) 取最近的 9 人。
 *
 * 与 B 的差别：优先选择"实力接近且不确定度接近"的玩家，
 * 避免把 700 分的新人和 300 分的老人塞进同一局（老手分数稳定但新人波动大）。
 */
public class TrueSkillMatcher implements Matcher {

    /** 不确定度差异的惩罚系数 */
    private static final double SIGMA_PENALTY = 0.6;

    private final Random rng;

    public TrueSkillMatcher(long seed) {
        this.rng = new Random(seed);
    }

    @Override
    public String name() {
        return "TRUESKILL_NEAREST";
    }

    @Override
    public List<Rating> select(List<Rating> pool, int size) {
        Rating anchor = pool.get(rng.nextInt(pool.size()));
        List<Rating> sorted = new ArrayList<>(pool);
        sorted.sort(Comparator.comparingDouble(r -> distance(anchor, r)));
        return new ArrayList<>(sorted.subList(0, Math.min(size, sorted.size())));
    }

    private double distance(Rating anchor, Rating other) {
        double muDiff = Math.abs(anchor.getMu() - other.getMu());
        double sigmaDiff = Math.abs(anchor.getSigma() - other.getSigma());
        return muDiff + SIGMA_PENALTY * sigmaDiff;
    }
}
