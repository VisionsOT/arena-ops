package com.arenaops.vo;

import com.arenaops.entity.MatchPlayer;
import com.arenaops.entity.Player;
import lombok.Data;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 对局详情里的参与者：玩家明细 + 昵称/游戏内 ID。
 */
@Data
public class MatchPlayerVO {

    private Long id;
    private Long matchId;
    private Long playerId;
    private String nickname;
    private String gameUid;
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

    public static MatchPlayerVO of(MatchPlayer mp, Player player) {
        MatchPlayerVO vo = new MatchPlayerVO();
        vo.id = mp.getId();
        vo.matchId = mp.getMatchId();
        vo.playerId = mp.getPlayerId();
        if (player != null) {
            vo.nickname = player.getNickname();
            vo.gameUid = player.getGameUid();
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
