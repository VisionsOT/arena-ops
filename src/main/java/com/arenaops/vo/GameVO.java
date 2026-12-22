package com.arenaops.vo;

import lombok.Data;

/**
 * 游戏目录项：编码、展示名、状态与可用方法数量。
 */
@Data
public class GameVO {

    private String code;
    private String name;
    private String status;
    private int methodCount;
    private int generalMethodCount;
    private int gameSpecificMethodCount;
}
