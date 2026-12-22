package com.arenaops.mapper;

import com.arenaops.entity.MatchPlayer;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
 * match_player 读写：管理员导入批量写入 + 实验/专属方法读取位置分布。
 */
public interface MatchPlayerMapper {

    int insertIgnoreBatch(@Param("list") List<MatchPlayer> list);

    /** 按数据集统计每个玩家的位置出场次数（player_id 升序、次数降序、位置名升序） */
    List<Map<String, Object>> findRoleCounts(@Param("datasetVersion") String datasetVersion);
}
