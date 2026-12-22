package com.arenaops.mapper;

import com.arenaops.entity.MatchPlayer;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 管理员导入专用：match_player 批量写入（唯一键 (match_id, player_id) 幂等）。
 */
public interface MatchPlayerMapper {

    int insertIgnoreBatch(@Param("list") List<MatchPlayer> list);
}
