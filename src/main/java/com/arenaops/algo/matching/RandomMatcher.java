package com.arenaops.algo.matching;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 对照组 A：随机抽取 10 人（"先排到谁算谁"，业界最粗糙的做法）
 */
public class RandomMatcher implements Matcher {

    private final Random rng;

    public RandomMatcher(long seed) {
        this.rng = new Random(seed);
    }

    @Override
    public String name() {
        return "RANDOM";
    }

    @Override
    public List<Rating> select(List<Rating> pool, int size) {
        List<Rating> copy = new ArrayList<>(pool);
        java.util.Collections.shuffle(copy, rng);
        return new ArrayList<>(copy.subList(0, Math.min(size, copy.size())));
    }
}
