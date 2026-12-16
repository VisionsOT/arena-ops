package com.arenaops.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 风控特征装载用的对局明细行（只读 match_player / game_match，不含真值）。
 */
@Data
public class RiskMatchRow {

    private Long playerId;
    private LocalDateTime startTime;
    private Long matchId;
    private Integer result;
    private BigDecimal accuracy;
    private Integer apm;
    private Integer eventCount;
    private Integer deaths;
    private Integer damage;
}
