package com.arenaops.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 玩家主数据（对应 player）：只含"系统观测值"，真实技能在 player_ground_truth。
 */
@Data
public class Player {

    private Long id;
    private String gameUid;
    private String nickname;
    private String region;
    private Integer level;
    private java.math.BigDecimal mmr;
    private java.math.BigDecimal mmrSigma;
    private Integer matchesPlayed;
    private Integer winCount;
    private Integer reportCount30d;
    private Integer status;
    private LocalDateTime bannedUntil;
    private LocalDateTime lastActiveAt;
    private String datasetVersion;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
