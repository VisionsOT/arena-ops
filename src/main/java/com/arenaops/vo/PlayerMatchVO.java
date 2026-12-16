package com.arenaops.vo;

import com.arenaops.entity.GameMatch;
import com.arenaops.entity.MatchPlayer;
import lombok.Data;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;

/**
 * 玩家视角的一场比赛明细：对局信息 + 该玩家当场数据。
 */
@Data
public class PlayerMatchVO {

    private Long matchId;
    private String matchUid;
    private String mode;
    private LocalDateTime startTime;
    private Integer durationSec;
    private Integer winningTeam;
    private BigDecimal qualityScore;
    private BigDecimal mmrGap;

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
    private Double kda;

    public static PlayerMatchVO of(MatchPlayer mp, GameMatch match) {
        PlayerMatchVO vo = new PlayerMatchVO();
        vo.matchId = mp.getMatchId();
        if (match != null) {
            vo.matchUid = match.getMatchUid();
            vo.mode = match.getMode();
            vo.startTime = match.getStartTime();
            vo.durationSec = match.getDurationSec();
            vo.winningTeam = match.getWinningTeam();
            vo.qualityScore = match.getQualityScore();
            vo.mmrGap = match.getMmrGap();
        }
        vo.team = mp.getTeam();
        vo.roleName = mp.getRoleName();
        vo.heroId = mp.getHeroId();
        vo.result = mp.getResult();
        vo.kills = mp.getKills();
        vo.deaths = mp.getDeaths();
        vo.assists = mp.getAssists();
        vo.accuracy = mp.getAccuracy();
        vo.apm = mp.getApm();
        vo.damage = mp.getDamage();
        vo.gold = mp.getGold();
        vo.eventCount = mp.getEventCount();
        int k = mp.getKills() == null ? 0 : mp.getKills();
        int d = mp.getDeaths() == null ? 0 : mp.getDeaths();
        int a = mp.getAssists() == null ? 0 : mp.getAssists();
        vo.kda = BigDecimal.valueOf(k + a)
                .divide(BigDecimal.valueOf(Math.max(d, 1)), 2, RoundingMode.HALF_UP)
                .doubleValue();
        return vo;
    }
}
