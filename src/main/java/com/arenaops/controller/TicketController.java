package com.arenaops.controller;

import com.arenaops.annotation.OpLog;
import com.arenaops.annotation.RequireRole;
import com.arenaops.common.PageResult;
import com.arenaops.common.Result;
import com.arenaops.dto.AppealReviewDTO;
import com.arenaops.dto.TicketAssignDTO;
import com.arenaops.dto.TicketCreateDTO;
import com.arenaops.dto.TicketReplyDTO;
import com.arenaops.service.TicketService;
import com.arenaops.vo.TicketVO;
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
 * 举报/申诉工单（N5/N10）。
 */
@RestController
@RequestMapping("/api/tickets")
@RequiredArgsConstructor
@Validated
public class TicketController {

    private final TicketService ticketService;

    @GetMapping
    @RequireRole({"ADMIN", "OPERATOR"})
    public Result<PageResult<TicketVO>> page(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Long playerId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.ok(ticketService.page(status, type, playerId, page, size));
    }

    /** 登录用户（玩家提交举报/申诉；管理侧可代提） */
    @PostMapping
    @OpLog(module = "TICKET", action = "CREATE")
    public Result<TicketVO> create(@Valid @RequestBody TicketCreateDTO dto) {
        return Result.ok(ticketService.create(dto));
    }

    /** 详情：本人或有权限角色 */
    @GetMapping("/{id}")
    public Result<TicketVO> detail(@PathVariable Long id) {
        return Result.ok(ticketService.detail(id));
    }

    @PostMapping("/{id}/assign")
    @RequireRole({"ADMIN", "OPERATOR"})
    @OpLog(module = "TICKET", action = "ASSIGN")
    public Result<TicketVO> assign(@PathVariable Long id, @RequestBody(required = false) TicketAssignDTO dto) {
        return Result.ok(ticketService.assign(id, dto == null ? null : dto.getAssigneeId()));
    }

    @PostMapping("/{id}/resolve")
    @RequireRole({"ADMIN", "OPERATOR"})
    @OpLog(module = "TICKET", action = "RESOLVE")
    public Result<TicketVO> resolve(@PathVariable Long id, @Valid @RequestBody TicketReplyDTO dto) {
        return Result.ok(ticketService.resolve(id, dto.getReply()));
    }

    @PostMapping("/{id}/reject")
    @RequireRole({"ADMIN", "OPERATOR"})
    @OpLog(module = "TICKET", action = "REJECT")
    public Result<TicketVO> reject(@PathVariable Long id, @Valid @RequestBody TicketReplyDTO dto) {
        return Result.ok(ticketService.reject(id, dto.getReply()));
    }

    /** 申诉二次复核：ADMIN 且须与首次复核人不同 */
    @PostMapping("/{id}/appeal-review")
    @RequireRole({"ADMIN"})
    @OpLog(module = "TICKET", action = "APPEAL_REVIEW")
    public Result<TicketVO> appealReview(@PathVariable Long id, @Valid @RequestBody AppealReviewDTO dto) {
        return Result.ok(ticketService.appealReview(id, dto));
    }
}
