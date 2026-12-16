package com.arenaops.controller;

import com.arenaops.annotation.RequireRole;
import com.arenaops.common.Result;
import com.arenaops.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 报表接口（N7/N8）。
 */
@RestController
@RequestMapping("/api/stats")
@RequiredArgsConstructor
public class StatsController {

    private final ReportService reportService;

    @GetMapping("/match-quality")
    @RequireRole({"ANALYST", "ADMIN"})
    public Result<List<Map<String, Object>>> matchQuality(@RequestParam(defaultValue = "30") int days) {
        return Result.ok(reportService.matchQualityTrend(days));
    }

    @GetMapping("/ban-trend")
    @RequireRole({"ANALYST", "ADMIN"})
    public Result<List<Map<String, Object>>> banTrend(@RequestParam(defaultValue = "30") int days) {
        return Result.ok(reportService.banTrend(days));
    }

    @GetMapping("/cheat-types")
    @RequireRole({"ANALYST", "ADMIN"})
    public Result<Map<String, Long>> cheatTypes() {
        return Result.ok(reportService.cheatTypeStats());
    }
}
