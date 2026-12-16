package com.arenaops.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 举报/申诉工单（ticket）。
 */
@Data
public class Ticket {

    private Long id;
    private String type;
    private String title;
    private String content;
    private Long playerId;
    private Long targetPlayerId;
    private Long matchId;
    private Long punishmentId;
    private String priority;
    private String status;
    private Long assigneeId;
    private Long firstReviewerId;
    private Long reviewerId;
    private String reply;
    private LocalDateTime resolvedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
