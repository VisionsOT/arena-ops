package com.arenaops.mapper;

import com.arenaops.entity.MatchEvent;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface MatchEventMapper {

    List<MatchEvent> findByMatchId(@Param("matchId") Long matchId);
}
