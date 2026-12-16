package com.arenaops.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 对局主表（对应 game_match）
 */
@Data
public class GameMatch {

    private Long id;
    private String matchUid;
    private String mode;
    private LocalDateTime startTime;
    private Integer durationSec;
    private Integer winningTeam;
    private BigDecimal avgMmr;
    private BigDecimal mmrGap;
    private BigDecimal qualityScore;
    private Integer anomalyFlag;
    private String datasetVersion;
    private LocalDateTime createdAt;
}
