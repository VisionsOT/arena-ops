package com.arenaops.entity;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 玩家-对局明细（对应 match_player），反作弊特征的来源。
 */
@Data
public class MatchPlayer {

    private Long id;
    private Long matchId;
    private Long playerId;
    private Integer team;
    private String roleName;
    private Integer heroId;
    private Integer result;
    private Integer kills;
    private Integer deaths;
    private Integer assists;
    private BigDecimal accuracy;
    private Integer apm;
    private Integer damage;
    private Integer gold;
    private Integer eventCount;
}
