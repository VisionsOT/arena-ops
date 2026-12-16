package com.arenaops.controller;

import com.arenaops.annotation.OpLog;
import com.arenaops.annotation.RequireRole;
import com.arenaops.common.BusinessException;
import com.arenaops.common.ErrorCode;
import com.arenaops.common.PageResult;
import com.arenaops.common.Result;
import com.arenaops.dto.MatchExperimentDTO;
import com.arenaops.entity.MatchExperiment;
import com.arenaops.mapper.MatchExperimentMapper;
import com.arenaops.service.ExperimentService;
import com.arenaops.vo.ExperimentVO;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 匹配实验台（E1）：三算法 × 两种分队策略在同一批数据上的对照实验。
 */
@RestController
@RequestMapping("/api/experiments/match")
@RequiredArgsConstructor
@Validated
public class ExperimentController {

    private final ExperimentService experimentService;
    private final MatchExperimentMapper experimentMapper;

    /**
     * 跑批。algorithm 传 ALL 时一次跑三种算法（同一分队策略）。
     * 幂等：同数据集 + 同算法 + 同分队 + 同参数会直接返回上次结果；force=true 强制重跑。
     */
    @PostMapping("/run")
    @RequireRole({"ANALYST", "ADMIN"})
    @OpLog(module = "EXPERIMENT", action = "RUN_MATCH")
    public Result<List<ExperimentVO>> run(@Valid @RequestBody MatchExperimentDTO dto) {
        if ("ALL".equalsIgnoreCase(dto.getAlgorithm()) && (dto.getCombos() == null || dto.getCombos().isEmpty())) {
            String split = dto.getTeamSplit() == null ? "ENUM_OPT" : dto.getTeamSplit();
            List<String> combos = new ArrayList<>();
            combos.add("RANDOM:" + split);
            combos.add("ELO:" + split);
            combos.add("TRUESKILL:" + split);
            combos.add("HYBRID:" + split);
            dto.setCombos(combos);
        }
        List<ExperimentVO> list = experimentService.runMatchExperiment(dto);
        if (list.isEmpty()) {
            throw new BusinessException(ErrorCode.INTERNAL, "实验未产生结果");
        }
        return Result.ok(list);
    }

    @GetMapping
    @RequireRole({"ANALYST", "ADMIN"})
    public Result<PageResult<ExperimentVO>> page(@RequestParam(required = false) String algorithm,
                                                 @RequestParam(required = false) String status,
                                                 @RequestParam(defaultValue = "1") int page,
                                                 @RequestParam(defaultValue = "10") int size) {
        PageHelper.startPage(page, Math.min(size, 100));
        List<MatchExperiment> rows = experimentMapper.page(algorithm, status);
        PageInfo<MatchExperiment> info = new PageInfo<>(rows);
        List<ExperimentVO> vos = new ArrayList<>();
        for (MatchExperiment e : info.getList()) {
            vos.add(experimentService.detail(e.getId()));
        }
        return Result.ok(PageResult.of(vos, info.getTotal(), page, size));
    }

    @GetMapping("/{id}")
    @RequireRole({"ANALYST", "ADMIN"})
    public Result<ExperimentVO> detail(@PathVariable Long id) {
        return Result.ok(experimentService.detail(id));
    }

    /** 实验指标长表视图（map 形式，前端可直接绘图） */
    @GetMapping("/{id}/metrics")
    @RequireRole({"ANALYST", "ADMIN"})
    public Result<Map<String, Double>> metrics(@PathVariable Long id) {
        return Result.ok(experimentService.detail(id).getMetrics());
    }

    /** 对照：ids=12,13,14 */
    @GetMapping("/compare")
    @RequireRole({"ANALYST", "ADMIN"})
    public Result<List<ExperimentVO>> compare(@RequestParam String ids) {
        return Result.ok(experimentService.compare(ids));
    }

    /** 最近一次成功实验（前端首屏用） */
    @GetMapping("/latest")
    @RequireRole({"ANALYST", "ADMIN"})
    public Result<List<ExperimentVO>> latest() {
        List<ExperimentVO> all = experimentService.list(null, "SUCCESS");
        return Result.ok(all.size() > 6 ? all.subList(0, 6) : all);
    }

    /** 数据集版本清单（用于选择评测批次） */
    @GetMapping("/datasets")
    @RequireRole({"ANALYST", "ADMIN"})
    public Result<List<String>> datasets() {
        List<MatchExperiment> all = experimentMapper.page(null, null);
        List<String> versions = new ArrayList<>();
        for (MatchExperiment e : all) {
            if (e.getDatasetVersion() != null && !versions.contains(e.getDatasetVersion())) {
                versions.add(e.getDatasetVersion());
            }
        }
        return Result.ok(versions);
    }
}
