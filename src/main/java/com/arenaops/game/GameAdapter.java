package com.arenaops.game;

import java.util.List;

/**
 * 游戏适配接口：只描述游戏身份与专属方法，通用方法由 MethodRegistry 统一提供。
 */
public interface GameAdapter {

    /** 稳定游戏编码，如 LOL */
    String code();

    /** 展示名 */
    String displayName();

    /** 该游戏专属方法（GAME_SPECIFIC）；通用方法不在这里重复注册 */
    List<MethodDescriptor> methods();
}
