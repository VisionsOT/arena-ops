package com.arenaops.controller;

import com.arenaops.annotation.OpLog;
import com.arenaops.annotation.RequireRole;
import com.arenaops.common.PageResult;
import com.arenaops.common.Result;
import com.arenaops.dto.PunishmentCreateDTO;
import com.arenaops.dto.PunishmentRevokeDTO;
import com.arenaops.entity.Punishment;
import com.arenaops.service.PunishmentService;
import com.arenaops.vo.PunishmentVO;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;

/**
 * 处罚（N5）：列表、直接创建、撤销。
 */
@RestController
@RequestMapping("/api/punishments")
@RequiredArgsConstructor
@Validated
public class PunishmentController {

    private final PunishmentService punishmentService;

    @GetMapping
    @RequireRole({"ADMIN", "ANALYST", "OPERATOR"})
    public Result<PageResult<PunishmentVO>> page(
            @RequestParam(required = false) Long playerId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.ok(punishmentService.page(playerId, status, type, page, size));
    }

    @GetMapping("/{id}")
    @RequireRole({"ADMIN", "ANALYST", "OPERATOR"})
    public Result<PunishmentVO> detail(@PathVariable Long id) {
        return Result.ok(punishmentService.detail(id));
    }

    @PostMapping
    @RequireRole({"ADMIN", "OPERATOR"})
    @OpLog(module = "PUNISH", action = "CREATE")
    public Result<Punishment> create(@Valid @RequestBody PunishmentCreateDTO dto) {
        return Result.ok(punishmentService.create(dto, null));
    }

    @PostMapping("/{id}/revoke")
    @RequireRole({"ADMIN"})
    @OpLog(module = "PUNISH", action = "REVOKE")
    public Result<Void> revoke(@PathVariable Long id, @Valid @RequestBody PunishmentRevokeDTO dto) {
        punishmentService.revoke(id, dto.getReason());
        return Result.ok();
    }
}
