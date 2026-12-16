package com.arenaops.controller;

import com.arenaops.annotation.OpLog;
import com.arenaops.annotation.RequireRole;
import com.arenaops.common.PageResult;
import com.arenaops.common.Result;
import com.arenaops.dto.EconomyConfigUpdateDTO;
import com.arenaops.dto.EconomySimDTO;
import com.arenaops.entity.EconomyConfig;
import com.arenaops.entity.EconomySimDaily;
import com.arenaops.entity.EconomySimRun;
import com.arenaops.service.EconomyService;
import com.arenaops.vo.EconomyRunDetailVO;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.util.List;

/**
 * 经济模拟（N6）。
 */
@RestController
@RequestMapping("/api/economy")
@RequiredArgsConstructor
@Validated
public class EconomyController {

    private final EconomyService economyService;

    @GetMapping("/config")
    @RequireRole({"ANALYST", "ADMIN"})
    public Result<List<EconomyConfig>> config() {
        return Result.ok(economyService.configs());
    }

    @PutMapping("/config")
    @RequireRole({"ADMIN"})
    @OpLog(module = "ECONOMY", action = "UPDATE_CONFIG")
    public Result<List<EconomyConfig>> updateConfig(@Valid @RequestBody EconomyConfigUpdateDTO dto) {
        economyService.updateConfigs(dto.getValues());
        return Result.ok(economyService.configs());
    }

    @PostMapping("/simulate")
    @RequireRole({"ANALYST", "ADMIN"})
    @OpLog(module = "ECONOMY", action = "SIMULATE")
    public Result<EconomyRunDetailVO> simulate(@Valid @RequestBody EconomySimDTO dto) {
        return Result.ok(economyService.simulate(dto));
    }

    @GetMapping("/runs")
    @RequireRole({"ANALYST", "ADMIN"})
    public Result<PageResult<EconomySimRun>> runs(@RequestParam(defaultValue = "1") int page,
                                                  @RequestParam(defaultValue = "10") int size) {
        return Result.ok(economyService.runs(page, size));
    }

    @GetMapping("/runs/compare")
    @RequireRole({"ANALYST", "ADMIN"})
    public Result<List<EconomyRunDetailVO>> compare(@RequestParam String ids) {
        return Result.ok(economyService.compare(ids));
    }

    @GetMapping("/runs/{id}")
    @RequireRole({"ANALYST", "ADMIN"})
    public Result<EconomyRunDetailVO> runDetail(@PathVariable Long id) {
        return Result.ok(economyService.runDetail(id));
    }

    @GetMapping("/runs/{id}/daily")
    @RequireRole({"ANALYST", "ADMIN"})
    public Result<List<EconomySimDaily>> daily(@PathVariable Long id) {
        return Result.ok(economyService.daily(id));
    }
}
