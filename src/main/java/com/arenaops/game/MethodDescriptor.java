package com.arenaops.game;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 方法描述：方法目录的统一结构。
 * scope=GENERAL 任何数据集可跑；scope=GAME_SPECIFIC 必须带 gameCode。
 * status=ACTIVE 可选用；PLANNED 仅在目录中展示（前端禁用）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MethodDescriptor {

    private String code;
    private String name;
    private String scope;
    private String gameCode;
    private String category;
    private String version;
    private String description;
    private String status;
    private List<String> params;
}
