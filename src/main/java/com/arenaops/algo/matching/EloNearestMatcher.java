package com.arenaops.algo.matching;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * 对照组 B：以随机玩家为锚点，取评分最近的 9 人（ELO 最近邻）
 */
public class EloNearestMatcher implements Matcher {

    private final Random rng;

    public EloNearestMatcher(long seed) {
        this.rng = new Random(seed);
    }

    @Override
    public String name() {
        return "ELO_NEAREST";
    }

    @Override
    public List<Rating> select(List<Rating> pool, int size) {
        Rating anchor = pool.get(rng.nextInt(pool.size()));
        List<Rating> sorted = new ArrayList<>(pool);
        sorted.sort(Comparator.comparingDouble(r -> Math.abs(r.getMu() - anchor.getMu())));
        return new ArrayList<>(sorted.subList(0, Math.min(size, sorted.size())));
    }
}
