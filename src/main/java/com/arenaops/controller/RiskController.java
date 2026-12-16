package com.arenaops.controller;

import com.arenaops.annotation.OpLog;
import com.arenaops.annotation.RequireRole;
import com.arenaops.common.PageResult;
import com.arenaops.common.Result;
import com.arenaops.dto.ConfirmRiskDTO;
import com.arenaops.dto.RejectRiskDTO;
import com.arenaops.dto.RiskRuleUpdateDTO;
import com.arenaops.dto.RiskScanDTO;
import com.arenaops.entity.RiskRule;
import com.arenaops.service.ExperimentService;
import com.arenaops.service.RiskService;
import com.arenaops.vo.RiskRecalibrateVO;
import com.arenaops.vo.RiskScanVO;
import com.arenaops.vo.RiskStatsVO;
import com.arenaops.vo.RiskTaskDetailVO;
import com.arenaops.vo.RiskTaskVO;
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
import java.math.BigDecimal;
import java.util.List;

/**
 * 风控（N4）：扫描 → 任务 → 复核 → 规则/统计/校准。
 */
@RestController
@RequestMapping("/api/risk")
@RequiredArgsConstructor
@Validated
public class RiskController {

    private final RiskService riskService;
    private final ExperimentService experimentService;

    @PostMapping("/scan")
    @RequireRole({"ANALYST", "ADMIN"})
    @OpLog(module = "RISK", action = "SCAN")
    public Result<RiskScanVO> scan(@RequestBody(required = false) RiskScanDTO dto) {
        return Result.ok(riskService.scan(dto == null ? new RiskScanDTO() : dto));
    }

    @GetMapping("/tasks")
    @RequireRole({"ADMIN", "ANALYST", "OPERATOR"})
    public Result<PageResult<RiskTaskVO>> tasks(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String model,
            @RequestParam(required = false) BigDecimal minScore,
            @RequestParam(required = false) Long playerId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.ok(riskService.page(status, model, minScore, playerId, page, size));
    }

    @GetMapping("/tasks/{id}")
    @RequireRole({"ADMIN", "ANALYST", "OPERATOR"})
    public Result<RiskTaskDetailVO> taskDetail(@PathVariable Long id) {
        return Result.ok(riskService.detail(id));
    }

    @PostMapping("/tasks/{id}/confirm")
    @RequireRole({"ADMIN", "ANALYST", "OPERATOR"})
    @OpLog(module = "RISK", action = "CONFIRM")
    public Result<Void> confirm(@PathVariable Long id, @Valid @RequestBody ConfirmRiskDTO dto) {
        riskService.confirm(id, dto);
        return Result.ok();
    }

    @PostMapping("/tasks/{id}/reject")
    @RequireRole({"ADMIN", "ANALYST", "OPERATOR"})
    @OpLog(module = "RISK", action = "REJECT")
    public Result<Void> reject(@PathVariable Long id, @Valid @RequestBody RejectRiskDTO dto) {
        riskService.reject(id, dto);
        return Result.ok();
    }

    @GetMapping("/rules")
    @RequireRole({"ANALYST", "ADMIN"})
    public Result<List<RiskRule>> rules() {
        return Result.ok(riskService.rules());
    }

    @PutMapping("/rules/{id}")
    @RequireRole({"ADMIN"})
    @OpLog(module = "RISK", action = "UPDATE_RULE")
    public Result<RiskRule> updateRule(@PathVariable Long id, @RequestBody RiskRuleUpdateDTO dto) {
        return Result.ok(riskService.updateRule(id, dto));
    }

    /** E2 评测：规则 / 加权 / 逻辑回归的混淆矩阵、分型召回、阈值-F1 曲线 */
    @GetMapping("/stats")
    @RequireRole({"ANALYST", "ADMIN"})
    public Result<RiskStatsVO> stats(@RequestParam(required = false) String datasetVersion) {
        return Result.ok(experimentService.riskStats(datasetVersion));
    }

    /** 阈值校准（ADMIN，幂等）：默认同时校准加权与逻辑回归，可传 model 只校准一个 */
    @PostMapping("/recalibrate")
    @RequireRole({"ADMIN"})
    @OpLog(module = "RISK", action = "RECALIBRATE")
    public Result<List<RiskRecalibrateVO>> recalibrate(@RequestParam(required = false) String model) {
        return Result.ok(experimentService.recalibrateRisk(model));
    }
}
