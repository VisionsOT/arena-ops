package com.arenaops.mapper;

import com.arenaops.entity.GameMatch;
import com.arenaops.entity.MatchPlayer;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public interface GameMatchMapper {

    List<GameMatch> page(@Param("mode") String mode,
                         @Param("from") LocalDateTime from,
                         @Param("to") LocalDateTime to,
                         @Param("anomaly") Integer anomaly,
                         @Param("minQuality") BigDecimal minQuality);

    GameMatch findById(@Param("id") Long id);

    List<MatchPlayer> findPlayers(@Param("matchId") Long matchId);

    /** 玩家最近 N 场明细（按对局时间倒序） */
    List<MatchPlayer> findRecentByPlayer(@Param("playerId") Long playerId, @Param("limit") int limit);

    /** 对局时间（用于详情页展示与反作弊时间对齐） */
    LocalDateTime findMatchTime(@Param("matchId") Long matchId);

    int countAll();

    /** 幂等导入：match_uid 唯一键 + INSERT IGNORE */
    int insertIgnore(GameMatch match);

    /** 导入用：批量查询已存在的 match_uid */
    List<String> findExistingMatchUids(@Param("uids") List<String> uids);

    /** 导入用：按 match_uid 批量查回主键 */
    List<GameMatch> findByMatchUids(@Param("uids") List<String> uids);

    /** 导入用：批量插入（调用方保证 match_uid 不重复） */
    int insertBatch(@Param("list") List<GameMatch> matches);
}
