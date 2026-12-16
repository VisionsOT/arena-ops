package com.arenaops.controller;

import com.arenaops.annotation.OpLog;
import com.arenaops.annotation.RequireRole;
import com.arenaops.common.Result;
import com.arenaops.common.UserContext;
import com.arenaops.dto.ConfigUpdateDTO;
import com.arenaops.service.ConfigService;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;
import java.util.Map;

/**
 * 系统配置（N8，ADMIN）：经济参数与风控全局阈值。
 */
@RestController
@RequestMapping("/api/config")
@RequiredArgsConstructor
@Validated
public class ConfigController {

    private final ConfigService configService;

    @GetMapping
    @RequireRole({"ADMIN"})
    public Result<List<Map<String, Object>>> list() {
        return Result.ok(configService.list());
    }

    @PutMapping("/{key}")
    @RequireRole({"ADMIN"})
    @OpLog(module = "CONFIG", action = "UPDATE")
    public Result<Void> update(@PathVariable String key, @Valid @RequestBody ConfigUpdateDTO dto) {
        configService.update(key, dto.getValue(), UserContext.userId());
        return Result.ok();
    }
}
