package com.arenaops.controller;

import com.arenaops.annotation.RequireRole;
import com.arenaops.common.BusinessException;
import com.arenaops.common.ErrorCode;
import com.arenaops.common.Result;
import com.arenaops.service.AuthService;
import com.arenaops.service.PlayerService;
import com.arenaops.service.PunishmentService;
import com.arenaops.vo.PlayerMatchVO;
import com.arenaops.vo.PunishmentVO;
import com.arenaops.vo.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 玩家自助接口（PLAYER）：我的战绩、我的处罚。
 * 通过 sys_user.player_id 绑定玩家；未绑定返回 422。
 */
@RestController
@RequestMapping("/api/my")
@RequiredArgsConstructor
public class MyController {

    private final AuthService authService;
    private final PlayerService playerService;
    private final PunishmentService punishmentService;

    @GetMapping("/matches")
    @RequireRole({"PLAYER"})
    public Result<List<PlayerMatchVO>> matches(@RequestParam(defaultValue = "20") int limit) {
        return Result.ok(playerService.matches(currentPlayerId(), limit));
    }

    @GetMapping("/punishments")
    @RequireRole({"PLAYER"})
    public Result<List<PunishmentVO>> punishments() {
        return Result.ok(punishmentService.listByPlayer(currentPlayerId()));
    }

    private Long currentPlayerId() {
        UserVO user = authService.current();
        if (user.getPlayerId() == null) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "当前账号未绑定玩家，请联系管理员");
        }
        return user.getPlayerId();
    }
}
