package com.arenaops.entity;

import lombok.Data;

/**
 * 对局关键事件（match_event，P1）。
 */
@Data
public class MatchEvent {

    private Long id;
    private Long matchId;
    private Long playerId;
    private Integer eventTime;
    private String eventType;
    private String payload;
}
