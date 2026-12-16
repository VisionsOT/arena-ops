package com.arenaops.controller;

import com.arenaops.annotation.OpLog;
import com.arenaops.annotation.RequireRole;
import com.arenaops.common.Result;
import com.arenaops.dto.TournamentCreateDTO;
import com.arenaops.dto.TournamentResultDTO;
import com.arenaops.service.TournamentService;
import com.arenaops.vo.StandingVO;
import com.arenaops.vo.TournamentPairingVO;
import com.arenaops.vo.TournamentVO;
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
import java.util.List;

/**
 * 赛制编排（N9）：瑞士轮。
 */
@RestController
@RequestMapping("/api/tournaments")
@RequiredArgsConstructor
@Validated
public class TournamentController {

    private final TournamentService tournamentService;

    @GetMapping
    @RequireRole({"ADMIN", "ANALYST", "OPERATOR"})
    public Result<List<TournamentVO>> list() {
        return Result.ok(tournamentService.list());
    }

    @PostMapping
    @RequireRole({"ADMIN"})
    @OpLog(module = "TOURNAMENT", action = "CREATE")
    public Result<TournamentVO> create(@Valid @RequestBody TournamentCreateDTO dto) {
        return Result.ok(tournamentService.create(dto));
    }

    @GetMapping("/{id}")
    @RequireRole({"ADMIN", "ANALYST", "OPERATOR"})
    public Result<TournamentVO> detail(@PathVariable Long id) {
        return Result.ok(tournamentService.detail(id));
    }

    /** 生成下一轮配对 */
    @PostMapping("/{id}/rounds")
    @RequireRole({"ADMIN"})
    @OpLog(module = "TOURNAMENT", action = "GENERATE_ROUND")
    public Result<List<TournamentPairingVO>> generateRound(@PathVariable Long id) {
        return Result.ok(tournamentService.generateNextRound(id));
    }

    /** 查看配对（可按轮次过滤） */
    @GetMapping("/{id}/pairings")
    @RequireRole({"ADMIN", "ANALYST", "OPERATOR"})
    public Result<List<TournamentPairingVO>> pairings(@PathVariable Long id,
                                                      @RequestParam(required = false) Integer roundNo) {
        return Result.ok(tournamentService.pairings(id, roundNo));
    }

    @GetMapping("/{id}/standings")
    @RequireRole({"ADMIN", "ANALYST", "OPERATOR"})
    public Result<List<StandingVO>> standings(@PathVariable Long id) {
        return Result.ok(tournamentService.standings(id));
    }

    /** 录入一场配对结果：1 A 胜 2 B 胜 */
    @PostMapping("/{id}/pairings/{pid}/result")
    @RequireRole({"ADMIN"})
    @OpLog(module = "TOURNAMENT", action = "SUBMIT_RESULT")
    public Result<TournamentPairingVO> submitResult(@PathVariable Long id,
                                                    @PathVariable Long pid,
                                                    @Valid @RequestBody TournamentResultDTO dto) {
        return Result.ok(tournamentService.submitResult(id, pid, dto.getResult()));
    }
}
