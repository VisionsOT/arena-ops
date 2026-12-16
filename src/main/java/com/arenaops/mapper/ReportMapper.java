package com.arenaops.mapper;

import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

public interface ReportMapper {

    int countBannedPlayers();

    int countActivePunishments();

    int countOpenTickets();

    int countExperiments();

    int countEconomyRuns();

    List<Map<String, Object>> matchQualityTrend(@Param("days") int days);

    List<Map<String, Object>> banTrend(@Param("days") int days);
}
