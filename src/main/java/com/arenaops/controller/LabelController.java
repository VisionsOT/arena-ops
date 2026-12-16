package com.arenaops.controller;

import com.arenaops.annotation.RequireRole;
import com.arenaops.common.Result;
import com.arenaops.service.ExperimentService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 评测集标签（仅 ANALYST/ADMIN）：真值只经 ExperimentService 装载。
 */
@RestController
@RequestMapping("/api/labels")
@RequiredArgsConstructor
public class LabelController {

    private final ExperimentService experimentService;

    @GetMapping
    @RequireRole({"ANALYST", "ADMIN"})
    public Result<List<Map<String, Object>>> labels() {
        return Result.ok(experimentService.labels());
    }
}
