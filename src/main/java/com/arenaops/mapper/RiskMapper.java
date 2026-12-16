package com.arenaops.mapper;

import com.arenaops.dto.RiskMatchRow;
import com.arenaops.entity.Player;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 风控特征装载：只读 player / game_match / match_player（禁止 join player_ground_truth）。
 */
public interface RiskMapper {

    List<Player> findPlayers(@Param("datasetVersion") String datasetVersion);

    List<RiskMatchRow> findMatchRows(@Param("datasetVersion") String datasetVersion);

    LocalDateTime findLatestMatchTime(@Param("datasetVersion") String datasetVersion);

    String findLatestDatasetVersion();
}
