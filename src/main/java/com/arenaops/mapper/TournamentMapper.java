package com.arenaops.mapper;

import com.arenaops.entity.Tournament;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface TournamentMapper {

    int insert(Tournament tournament);

    Tournament findById(@Param("id") Long id);

    List<Tournament> page();

    int updateStatus(@Param("id") Long id, @Param("status") String status);
}
