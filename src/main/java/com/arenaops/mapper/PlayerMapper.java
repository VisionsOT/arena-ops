package com.arenaops.mapper;

import com.arenaops.entity.Player;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

public interface PlayerMapper {

    List<Player> page(@Param("keyword") String keyword,
                      @Param("region") String region,
                      @Param("status") Integer status,
                      @Param("minMmr") Integer minMmr,
                      @Param("maxMmr") Integer maxMmr);

    Player findById(@Param("id") Long id);

    Player findByGameUid(@Param("gameUid") String gameUid);

    int updateStatus(@Param("id") Long id,
                     @Param("status") Integer status,
                     @Param("bannedUntil") java.time.LocalDateTime bannedUntil);

    int updateMmr(@Param("id") Long id,
                  @Param("mmr") double mmr,
                  @Param("sigma") double sigma,
                  @Param("matchesPlayed") int matchesPlayed,
                  @Param("winCount") int winCount);

    /** 模拟/实验用：一次性取回全部玩家的当前评分 */
    List<Player> findAllForSimulation(@Param("datasetVersion") String datasetVersion);

    /** 仅评测使用：真实技能（业务接口禁止调用） */
    List<Map<String, Object>> findGroundTruth(@Param("datasetVersion") String datasetVersion);

    int countAll();

    /** 导入用：批量查询已存在的 game_uid */
    List<String> findExistingGameUids(@Param("uids") List<String> uids);

    /** 导入用：按 game_uid 批量查回主键 */
    List<Player> findByGameUids(@Param("uids") List<String> uids);

    /** 导入用：批量插入（调用方保证 uid 不重复） */
    int insertBatch(@Param("list") List<Player> players);
}
