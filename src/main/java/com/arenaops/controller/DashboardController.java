package com.arenaops.controller;

import com.arenaops.common.Result;
import com.arenaops.service.ReportService;
import com.arenaops.vo.DashboardVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 仪表盘（N7）：按登录角色返回不同摘要。
 */
@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final ReportService reportService;

    @GetMapping("/summary")
    public Result<DashboardVO> summary() {
        return Result.ok(reportService.dashboardSummary());
    }
}
