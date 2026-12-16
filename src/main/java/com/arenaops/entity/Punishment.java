package com.arenaops.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 处罚记录（punishment）。
 */
@Data
public class Punishment {

    private Long id;
    private Long playerId;
    private String type;
    private String reason;
    private LocalDateTime startAt;
    private LocalDateTime endAt;
    private String status;
    private Long riskTaskId;
    private Long operatorId;
    private Long revokedBy;
    private LocalDateTime revokedAt;
    private String revokeReason;
    private LocalDateTime createdAt;
}
