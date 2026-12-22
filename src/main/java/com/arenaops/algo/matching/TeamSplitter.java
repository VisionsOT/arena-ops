package com.arenaops.algo.matching;

import java.util.List;

/**
 * 分队策略抽象：把匹配器挑出的 10 人拆成两队。
 * 通用实现为 TeamDivider（SNAKE / ENUM_OPT）；游戏专属策略（如 LoL 位置平衡）
 * 作为额外实现注入，不改变通用策略的行为。
 */
public interface TeamSplitter {

    /** 写入实验/指标的策略名，如 ENUM_OPT / SNAKE / LOL_ROLE_BALANCE */
    String name();

    List<List<Rating>> split(List<Rating> players);

    static TeamSplitter of(final TeamDivider.Mode mode) {
        return new TeamSplitter() {
            @Override
            public String name() {
                return mode.name();
            }

            @Override
            public List<List<Rating>> split(List<Rating> players) {
                return TeamDivider.split(players, mode);
            }
        };
    }
}
