package com.arenaops.vo;

import com.arenaops.entity.Player;
import lombok.Data;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 玩家视图：只暴露系统观测值，不含 player_ground_truth 的真值/作弊标签。
 */
@Data
public class PlayerVO {

    private Long id;
    private String gameUid;
    private String nickname;
    private String region;
    private Integer level;
    private BigDecimal mmr;
    private BigDecimal mmrSigma;
    private Integer matchesPlayed;
    private Integer winCount;
    private Double winRate;
    private Integer reportCount30d;
    private Integer status;
    private LocalDateTime bannedUntil;
    private LocalDateTime lastActiveAt;
    private String datasetVersion;
    private LocalDateTime createdAt;

    /** 详情接口返回最近对局；列表接口为 null（Jackson non_null 不输出） */
    private List<PlayerMatchVO> recentMatches;

    public static PlayerVO from(Player p) {
        PlayerVO vo = new PlayerVO();
        vo.id = p.getId();
        vo.gameUid = p.getGameUid();
        vo.nickname = p.getNickname();
        vo.region = p.getRegion();
        vo.level = p.getLevel();
        vo.mmr = p.getMmr();
        vo.mmrSigma = p.getMmrSigma();
        vo.matchesPlayed = p.getMatchesPlayed();
        vo.winCount = p.getWinCount();
        int played = p.getMatchesPlayed() == null ? 0 : p.getMatchesPlayed();
        int wins = p.getWinCount() == null ? 0 : p.getWinCount();
        if (played > 0) {
            vo.winRate = BigDecimal.valueOf(wins)
                    .divide(BigDecimal.valueOf(played), 4, RoundingMode.HALF_UP)
                    .doubleValue();
        } else {
            vo.winRate = 0.0;
        }
        vo.reportCount30d = p.getReportCount30d();
        vo.status = p.getStatus();
        vo.bannedUntil = p.getBannedUntil();
        vo.lastActiveAt = p.getLastActiveAt();
        vo.datasetVersion = p.getDatasetVersion();
        vo.createdAt = p.getCreatedAt();
        return vo;
    }
}
