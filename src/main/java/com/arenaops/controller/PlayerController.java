package com.arenaops.controller;

import com.arenaops.annotation.OpLog;
import com.arenaops.annotation.RequireRole;
import com.arenaops.common.PageResult;
import com.arenaops.common.Result;
import com.arenaops.dto.BanDTO;
import com.arenaops.dto.StatusDTO;
import com.arenaops.service.PlayerService;
import com.arenaops.service.PunishmentService;
import com.arenaops.vo.PlayerMatchVO;
import com.arenaops.vo.PlayerVO;
import com.arenaops.vo.PunishmentVO;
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
 * 玩家管理接口（N1）。
 * 列表/详情只返回 player 表观测值；封禁解封写操作记审计日志。
 */
@RestController
@RequestMapping("/api/players")
@RequiredArgsConstructor
@Validated
public class PlayerController {

    private final PlayerService playerService;
    private final PunishmentService punishmentService;

    /**
     * 玩家分页：关键词 / 区服 / 状态 / MMR 区间；sort=mmr|matchesPlayed|... order=asc|desc。
     */
    @GetMapping
    @RequireRole({"ADMIN", "ANALYST", "OPERATOR"})
    public Result<PageResult<PlayerVO>> page(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String region,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Integer minMmr,
            @RequestParam(required = false) Integer maxMmr,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.ok(playerService.page(keyword, region, status, minMmr, maxMmr,
                sort, order, page, size));
    }

    /**
     * 玩家详情（含最近 10 场对局）。
     */
    @GetMapping("/{id}")
    @RequireRole({"ADMIN", "ANALYST", "OPERATOR"})
    public Result<PlayerVO> detail(@PathVariable Long id) {
        return Result.ok(playerService.detail(id));
    }

    /**
     * 玩家最近对局明细。
     */
    @GetMapping("/{id}/matches")
    @RequireRole({"ADMIN", "ANALYST", "OPERATOR"})
    public Result<List<PlayerMatchVO>> matches(
            @PathVariable Long id,
            @RequestParam(defaultValue = "20") int limit) {
        return Result.ok(playerService.matches(id, limit));
    }

    /**
     * 玩家处罚记录（履约/风控查看）。
     */
    @GetMapping("/{id}/punishments")
    @RequireRole({"ADMIN", "ANALYST", "OPERATOR"})
    public Result<List<PunishmentVO>> punishments(@PathVariable Long id) {
        // 校验玩家存在（不存在返回 404）
        playerService.detail(id);
        return Result.ok(punishmentService.listByPlayer(id));
    }

    /**
     * 直接改玩家状态：1 正常（同时清空封禁到期）/ 0 封禁（需给 bannedUntil，永久封禁仅 ADMIN）。
     */
    @PutMapping("/{id}/status")
    @RequireRole({"ADMIN", "OPERATOR"})
    @OpLog(module = "PLAYER", action = "UPDATE_STATUS")
    public Result<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody StatusDTO dto) {
        playerService.updateStatus(id, dto);
        return Result.ok();
    }

    /**
     * 封禁：days ∈ {1,3,7,30}，0 或空表示永久（仅 ADMIN）。
     */
    @PostMapping("/{id}/ban")
    @RequireRole({"ADMIN", "OPERATOR"})
    @OpLog(module = "PLAYER", action = "BAN")
    public Result<Void> ban(@PathVariable Long id, @Valid @RequestBody BanDTO dto) {
        playerService.ban(id, dto);
        return Result.ok();
    }

    /**
     * 解封：状态恢复为 1 并清空封禁到期时间。
     */
    @PostMapping("/{id}/unban")
    @RequireRole({"ADMIN", "OPERATOR"})
    @OpLog(module = "PLAYER", action = "UNBAN")
    public Result<Void> unban(@PathVariable Long id) {
        playerService.unban(id);
        return Result.ok();
    }
}
