package com.arenaops.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 赛事（tournament）。
 */
@Data
public class Tournament {

    private Long id;
    private Long seasonId;
    private String name;
    private String format;
    private Integer totalRounds;
    private String status;
    /** 参赛玩家 ID 列表（JSON 数组，按种子顺序） */
    private String participantsJson;
    private Long createdBy;
    private LocalDateTime createdAt;
}
