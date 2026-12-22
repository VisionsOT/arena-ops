package com.arenaops.controller;

import com.arenaops.annotation.RequireRole;
import com.arenaops.common.PageResult;
import com.arenaops.common.Result;
import com.arenaops.entity.Dataset;
import com.arenaops.service.DatasetService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 数据集管理（ADMIN）：为通用/专属方法与管理员导入提供数据上下文。
 */
@RestController
@RequestMapping("/api/admin/datasets")
@RequiredArgsConstructor
public class DatasetController {

    private final DatasetService datasetService;

    @GetMapping
    @RequireRole({"ADMIN"})
    public Result<PageResult<Dataset>> page(
            @RequestParam(required = false) String gameCode,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.ok(datasetService.page(gameCode, status, page, size));
    }

    @GetMapping("/{datasetVersion}")
    @RequireRole({"ADMIN"})
    public Result<Dataset> detail(@PathVariable String datasetVersion) {
        return Result.ok(datasetService.get(datasetVersion));
    }
}
