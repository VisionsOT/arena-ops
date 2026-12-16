package com.arenaops.algo.matching;

import java.util.List;

/**
 * 匹配器：从候选池里挑出本局参赛者。
 * 三种实现对应 docs/04 §1.5 的三个对照组。
 */
public interface Matcher {

    String name();

    /** 从 pool 中挑选 size 名玩家（不得修改 pool） */
    List<Rating> select(List<Rating> pool, int size);
}
