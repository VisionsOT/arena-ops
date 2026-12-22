package com.arenaops.controller;

import com.arenaops.common.Result;
import com.arenaops.game.MethodDescriptor;
import com.arenaops.game.MethodRegistry;
import com.arenaops.vo.GameVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 游戏与方法目录（登录即可访问）。
 * GET /api/games                     游戏列表（LOL/GENERIC 及方法数量）
 * GET /api/games/{code}/methods      GENERAL + 该游戏 GAME_SPECIFIC 方法描述
 */
@RestController
@RequestMapping("/api/games")
@RequiredArgsConstructor
public class GameController {

    private final MethodRegistry methodRegistry;

    @GetMapping
    public Result<List<GameVO>> games() {
        return Result.ok(methodRegistry.games());
    }

    @GetMapping("/{code}/methods")
    public Result<List<MethodDescriptor>> methods(@PathVariable String code) {
        return Result.ok(methodRegistry.methodsFor(code));
    }
}
