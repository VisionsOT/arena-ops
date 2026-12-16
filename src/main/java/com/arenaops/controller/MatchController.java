package com.arenaops.controller;

import com.arenaops.annotation.RequireRole;
import com.arenaops.common.PageResult;
import com.arenaops.common.Result;
import com.arenaops.entity.GameMatch;
import com.arenaops.service.MatchService;
import com.arenaops.vo.MatchDetailVO;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 对局查询接口（N2）：分页筛选、详情（含参与者）、异常对局。
 */
@RestController
@RequestMapping("/api/matches")
@RequiredArgsConstructor
@Validated
public class MatchController {

    private final MatchService matchService;

    /**
     * 对局分页：模式 / 时间范围 / 异常标记 / 质量分下限；sort=startTime|qualityScore|mmrGap|aa。
     */
    @GetMapping
    @RequireRole({"ADMIN", "ANALYST", "OPERATOR"})
    public Result<PageResult<GameMatch>> page(
            @RequestParam(required = false) String mode,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime to,
            @RequestParam(required = false) Integer anomaly,
            @RequestParam(required = false) BigDecimal minQuality,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.ok(matchService.page(mode, from, to, anomaly, minQuality,
                sort, order, page, size));
    }

    /**
     * 异常对局列表（anomaly_flag = 1），按开始时间倒序。
     */
    @GetMapping("/anomalous")
    @RequireRole({"ADMIN", "ANALYST", "OPERATOR"})
    public Result<PageResult<GameMatch>> anomalous(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.ok(matchService.anomalous(page, size));
    }

    /**
     * 对局详情：主表 + 参与者（含昵称、KDA）。
     */
    @GetMapping("/{id}")
    @RequireRole({"ADMIN", "ANALYST", "OPERATOR"})
    public Result<MatchDetailVO> detail(@PathVariable Long id) {
        return Result.ok(matchService.detail(id));
    }
}
