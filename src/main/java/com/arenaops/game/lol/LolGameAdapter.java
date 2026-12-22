package com.arenaops.game.lol;

import com.arenaops.game.GameAdapter;
import com.arenaops.game.MethodDescriptor;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * LoL 游戏适配：注册 LoL 专属方法描述。
 * LOL_ROLE_BALANCE 已启用；其余 LoL 方法当前为计划中。
 */
@Component
public class LolGameAdapter implements GameAdapter {

    public static final String CODE = "LOL";
    public static final String SCOPE_GAME_SPECIFIC = "GAME_SPECIFIC";
    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_PLANNED = "PLANNED";

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public String displayName() {
        return "League of Legends";
    }

    @Override
    public List<MethodDescriptor> methods() {
        return Collections.unmodifiableList(Arrays.asList(
                MethodDescriptor.builder()
                        .code("LOL_ROLE_BALANCE")
                        .name("位置平衡分队")
                        .scope(SCOPE_GAME_SPECIFIC)
                        .gameCode(CODE)
                        .category("TEAM_SPLIT")
                        .version("1.0")
                        .status(STATUS_ACTIVE)
                        .description("在通用分队基础上增加 TOP/JUNGLE/MID/ADC/SUPPORT 位置平衡，仅 LoL 数据集可用")
                        .params(Arrays.asList("role_name", "mmr"))
                        .build(),
                MethodDescriptor.builder()
                        .code("LOL_RISK_FEATURES")
                        .name("LoL 风控特征包")
                        .scope(SCOPE_GAME_SPECIFIC)
                        .gameCode(CODE)
                        .category("RISK")
                        .version("1.0")
                        .status(STATUS_PLANNED)
                        .description("在通用 8 维特征之外增加 KDA、分均伤害、位置、英雄、queue、duration")
                        .params(Arrays.asList("role_name", "hero_id", "kda", "duration", "queue"))
                        .build(),
                MethodDescriptor.builder()
                        .code("LOL_EXTERNAL_VALIDATION")
                        .name("LoL 外部数据对照")
                        .scope(SCOPE_GAME_SPECIFIC)
                        .gameCode(CODE)
                        .category("VALIDATION")
                        .version("1.0")
                        .status(STATUS_PLANNED)
                        .description("真实 LoL 数据集与合成数据集在时长/胜率/KDA 上的外部对照")
                        .params(Arrays.asList("real_dataset", "synthetic_dataset"))
                        .build()
        ));
    }
}
