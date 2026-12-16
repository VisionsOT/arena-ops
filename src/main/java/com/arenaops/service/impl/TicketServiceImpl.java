package com.arenaops.service.impl;

import com.arenaops.common.BusinessException;
import com.arenaops.common.Constants;
import com.arenaops.common.ErrorCode;
import com.arenaops.common.PageResult;
import com.arenaops.common.UserContext;
import com.arenaops.dto.AppealReviewDTO;
import com.arenaops.dto.TicketCreateDTO;
import com.arenaops.entity.Player;
import com.arenaops.entity.Punishment;
import com.arenaops.entity.SysUser;
import com.arenaops.entity.Ticket;
import com.arenaops.mapper.PlayerMapper;
import com.arenaops.mapper.PunishmentMapper;
import com.arenaops.mapper.SysUserMapper;
import com.arenaops.mapper.TicketMapper;
import com.arenaops.service.NotificationService;
import com.arenaops.service.PunishmentService;
import com.arenaops.service.TicketService;
import com.arenaops.vo.TicketVO;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 工单业务实现。
 * 状态机：OPEN → PROCESSING → RESOLVED / REJECTED；申诉工单由 ADMIN 二次复核（BR-04 不同人）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TicketServiceImpl implements TicketService {

    private static final Set<String> TYPES = new HashSet<>(Arrays.asList("REPORT", "APPEAL", "OTHER"));
    private static final Set<String> PRIORITIES = new HashSet<>(Arrays.asList("LOW", "NORMAL", "HIGH"));
    private static final Set<String> DECISIONS = new HashSet<>(Arrays.asList("REVOKE", "MAINTAIN"));

    private final TicketMapper ticketMapper;
    private final PunishmentMapper punishmentMapper;
    private final SysUserMapper sysUserMapper;
    private final PlayerMapper playerMapper;
    private final PunishmentService punishmentService;
    private final NotificationService notificationService;

    @Override
    public PageResult<TicketVO> page(String status, String type, Long playerId, int page, int size) {
        int pageNum = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), Constants.MAX_PAGE_SIZE);
        PageHelper.startPage(pageNum, pageSize);
        List<Ticket> rows = ticketMapper.page(trimUpper(status), trimUpper(type), playerId);
        PageInfo<Ticket> info = new PageInfo<>(rows);
        Map<Long, Player> cache = new HashMap<>();
        List<TicketVO> vos = new ArrayList<>(info.getList().size());
        for (Ticket t : info.getList()) {
            Player player = cache.computeIfAbsent(t.getPlayerId(), playerMapper::findById);
            Player target = t.getTargetPlayerId() == null ? null
                    : cache.computeIfAbsent(t.getTargetPlayerId(), playerMapper::findById);
            vos.add(TicketVO.from(t, player, target));
        }
        return PageResult.of(vos, info.getTotal(), pageNum, pageSize);
    }

    @Override
    @Transactional
    public TicketVO create(TicketCreateDTO dto) {
        SysUser user = currentUser();
        String type = dto.getType() == null ? "" : dto.getType().trim().toUpperCase();
        if (!TYPES.contains(type)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "工单类型只能是 REPORT/APPEAL/OTHER");
        }
        boolean isPlayer = Constants.ROLE_PLAYER.equals(user.getRole());
        Long playerId;
        if (isPlayer) {
            playerId = user.getPlayerId();
            if (playerId == null) {
                throw new BusinessException(ErrorCode.UNPROCESSABLE, "当前账号未绑定玩家，无法提交工单");
            }
            if (dto.getPlayerId() != null && !playerId.equals(dto.getPlayerId())) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "只能为本人提交工单");
            }
        } else {
            playerId = dto.getPlayerId() != null ? dto.getPlayerId() : user.getPlayerId();
            if (playerId == null) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "请指定提交玩家");
            }
        }
        if (playerMapper.findById(playerId) == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "提交玩家不存在");
        }

        Long firstReviewerId = null;
        if ("APPEAL".equals(type)) {
            if (dto.getPunishmentId() == null) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "申诉必须关联处罚 ID");
            }
            Punishment punishment = punishmentMapper.findById(dto.getPunishmentId());
            if (punishment == null) {
                throw new BusinessException(ErrorCode.NOT_FOUND, "关联处罚不存在");
            }
            if (!punishment.getPlayerId().equals(playerId)) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "只能申诉本人的处罚");
            }
            if ("REVOKED".equals(punishment.getStatus())) {
                throw new BusinessException(ErrorCode.CONFLICT, "该处罚已撤销，无需申诉");
            }
            firstReviewerId = punishment.getOperatorId();
        }
        if (dto.getTargetPlayerId() != null && playerMapper.findById(dto.getTargetPlayerId()) == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "被举报玩家不存在");
        }
        String priority = dto.getPriority() == null ? "NORMAL" : dto.getPriority().trim().toUpperCase();
        if (!PRIORITIES.contains(priority)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "优先级只能是 LOW/NORMAL/HIGH");
        }

        Ticket t = new Ticket();
        t.setType(type);
        t.setTitle(dto.getTitle().trim());
        t.setContent(dto.getContent().trim());
        t.setPlayerId(playerId);
        t.setTargetPlayerId(dto.getTargetPlayerId());
        t.setMatchId(dto.getMatchId());
        t.setPunishmentId(dto.getPunishmentId());
        t.setPriority(priority);
        t.setStatus("OPEN");
        t.setFirstReviewerId(firstReviewerId);
        ticketMapper.insert(t);
        log.info("创建工单 id={} type={} playerId={} submitter={}", t.getId(), type, playerId, user.getUsername());
        return detail(t.getId());
    }

    @Override
    public TicketVO detail(Long id) {
        Ticket t = ticketMapper.findById(id);
        if (t == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "工单不存在");
        }
        SysUser user = currentUser();
        if (Constants.ROLE_PLAYER.equals(user.getRole())) {
            if (user.getPlayerId() == null || !user.getPlayerId().equals(t.getPlayerId())) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "只能查看本人的工单");
            }
        }
        Player player = playerMapper.findById(t.getPlayerId());
        Player target = t.getTargetPlayerId() == null ? null : playerMapper.findById(t.getTargetPlayerId());
        return TicketVO.from(t, player, target);
    }

    @Override
    @Transactional
    public TicketVO assign(Long id, Long assigneeId) {
        Ticket t = ticketMapper.findByIdForUpdate(id);
        if (t == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "工单不存在");
        }
        if (!"OPEN".equals(t.getStatus()) && !"PROCESSING".equals(t.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "工单已结束，不能接单");
        }
        Long target = assigneeId == null ? UserContext.userId() : assigneeId;
        SysUser assignee = sysUserMapper.findById(target);
        if (assignee == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "受理人不存在");
        }
        ticketMapper.updateAssign(id, target, "PROCESSING");
        notificationService.notifyUser(target, "SYSTEM", "新工单待处理",
                "工单 #" + id + "（" + t.getType() + "）" + t.getTitle() + " 已分配给您，请及时处理。", id);
        return detail(id);
    }

    @Override
    @Transactional
    public TicketVO resolve(Long id, String reply) {
        Ticket t = ticketMapper.findByIdForUpdate(id);
        if (t == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "工单不存在");
        }
        if ("APPEAL".equals(t.getType())) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "申诉工单请使用二次复核接口处理");
        }
        if (!"PROCESSING".equals(t.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "工单需先接单（PROCESSING）后才能处理完成");
        }
        String text = reply == null ? "" : reply.trim();
        ticketMapper.updateResult(id, "RESOLVED", text, UserContext.userId(), LocalDateTime.now());
        notificationService.notifyPlayer(t.getPlayerId(), "SYSTEM", "工单已处理",
                "您的工单 #" + id + " 已处理：" + text, id);
        log.info("工单完成 id={} reviewer={}", id, UserContext.userId());
        return detail(id);
    }

    @Override
    @Transactional
    public TicketVO reject(Long id, String reply) {
        Ticket t = ticketMapper.findByIdForUpdate(id);
        if (t == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "工单不存在");
        }
        if ("APPEAL".equals(t.getType())) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "申诉工单请使用二次复核接口处理");
        }
        if (!"OPEN".equals(t.getStatus()) && !"PROCESSING".equals(t.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "工单已结束，不能重复驳回");
        }
        String text = reply == null ? "" : reply.trim();
        ticketMapper.updateResult(id, "REJECTED", text, UserContext.userId(), LocalDateTime.now());
        notificationService.notifyPlayer(t.getPlayerId(), "SYSTEM", "工单已驳回",
                "您的工单 #" + id + " 未通过：" + text, id);
        log.info("工单驳回 id={} reviewer={}", id, UserContext.userId());
        return detail(id);
    }

    @Override
    @Transactional
    public TicketVO appealReview(Long id, AppealReviewDTO dto) {
        SysUser reviewer = currentUser();
        if (!Constants.ROLE_ADMIN.equals(reviewer.getRole())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "申诉二次复核需要 ADMIN 操作");
        }
        Ticket t = ticketMapper.findByIdForUpdate(id);
        if (t == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "工单不存在");
        }
        if (!"APPEAL".equals(t.getType())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "该工单不是申诉类型");
        }
        if (!"OPEN".equals(t.getStatus()) && !"PROCESSING".equals(t.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "该申诉已复核，不能重复处理");
        }
        Punishment punishment = t.getPunishmentId() == null ? null : punishmentMapper.findById(t.getPunishmentId());
        if (punishment == null) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "申诉关联的处罚不存在");
        }
        Long firstReviewer = t.getFirstReviewerId() != null ? t.getFirstReviewerId() : punishment.getOperatorId();
        if (reviewer.getId().equals(firstReviewer)) {
            throw new BusinessException(ErrorCode.UNPROCESSABLE, "二次复核人不能与首次复核人相同");
        }
        String decision = dto.getDecision() == null ? "" : dto.getDecision().trim().toUpperCase();
        if (!DECISIONS.contains(decision)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "复核结论只能是 REVOKE 或 MAINTAIN");
        }
        String reason = dto.getReason() == null ? "" : dto.getReason().trim();
        if ("REVOKE".equals(decision)) {
            if (!"ACTIVE".equals(punishment.getStatus())) {
                throw new BusinessException(ErrorCode.CONFLICT, "处罚当前不是 ACTIVE，无法撤销");
            }
            punishmentService.revoke(punishment.getId(), reason);
            ticketMapper.updateResult(id, "RESOLVED", reason, reviewer.getId(), LocalDateTime.now());
            notificationService.notifyPlayer(t.getPlayerId(), "APPEAL", "申诉通过",
                    "您的申诉 #" + id + " 已通过，处罚 #" + punishment.getId() + " 已撤销。理由：" + reason, id);
        } else {
            ticketMapper.updateResult(id, "REJECTED", reason, reviewer.getId(), LocalDateTime.now());
            notificationService.notifyPlayer(t.getPlayerId(), "APPEAL", "申诉维持原处罚",
                    "您的申诉 #" + id + " 经复核维持原处罚 #" + punishment.getId() + "。理由：" + reason, id);
        }
        log.info("申诉复核 id={} decision={} reviewer={} firstReviewer={}",
                id, decision, reviewer.getId(), firstReviewer);
        return detail(id);
    }

    private SysUser currentUser() {
        SysUser user = sysUserMapper.findById(UserContext.userId());
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "请先登录");
        }
        return user;
    }

    private String trimUpper(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim().toUpperCase();
        return t.isEmpty() ? null : t;
    }
}
