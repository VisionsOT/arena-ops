package com.arenaops.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 赛事配对（tournament_pairing）；playerB 为 NULL 表示轮空。
 */
@Data
public class TournamentPairing {

    private Long id;
    private Long tournamentId;
    private Integer roundNo;
    private Integer boardNo;
    private Long playerA;
    private Long playerB;
    /** 0 未打 1 A 胜 2 B 胜 */
    private Integer result;
    private BigDecimal scoreA;
    private BigDecimal scoreB;
    private LocalDateTime createdAt;
}
