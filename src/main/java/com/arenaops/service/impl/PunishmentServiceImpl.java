package com.arenaops.service.impl;

import com.arenaops.common.BusinessException;
import com.arenaops.common.Constants;
import com.arenaops.common.ErrorCode;
import com.arenaops.common.PageResult;
import com.arenaops.common.UserContext;
import com.arenaops.dto.PunishmentCreateDTO;
import com.arenaops.entity.Player;
import com.arenaops.entity.Punishment;
import com.arenaops.mapper.PlayerMapper;
import com.arenaops.mapper.PunishmentMapper;
import com.arenaops.service.NotificationService;
import com.arenaops.service.PunishmentService;
import com.arenaops.vo.PunishmentVO;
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
 * 处罚业务实现。
 * 规则：BR-12 封禁时长枚举（1/3/7/30 天、永久；永久仅 ADMIN）；
 *       BR-14 同一玩家同一时间只有一条 ACTIVE 处罚。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PunishmentServiceImpl implements PunishmentService {

    private static final Set<Integer> BAN_DAYS = new HashSet<>(Arrays.asList(0, 1, 3, 7, 30));
    private static final Set<String> TYPES = new HashSet<>(Arrays.asList("BAN", "WARN", "CREDIT"));

    private final PunishmentMapper punishmentMapper;
    private final PlayerMapper playerMapper;
    private final NotificationService notificationService;

    @Override
    @Transactional
    public Punishment create(PunishmentCreateDTO dto, Long riskTaskId) {
        String type = dto.getType() == null ? "BAN" : dto.getType().trim().toUpperCase();
        if (!TYPES.contains(type)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "处罚类型只能是 BAN/WARN/CREDIT");
        }
        Player player = playerMapper.findById(dto.getPlayerId());
        if (player == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "玩家不存在");
        }
        String reason = dto.getReason() == null ? "" : dto.getReason().trim();
        if (reason.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请填写处罚理由");
        }

        // 先把已到期的处罚释放，再检查 ACTIVE 唯一约束
        expireOverdueInternal(LocalDateTime.now());
        Punishment active = punishmentMapper.findActiveByPlayer(dto.getPlayerId());
        if (active != null) {
            throw new BusinessException(ErrorCode.CONFLICT,
                    "该玩家已有生效中的处罚 #" + active.getId() + "，请先撤销或等待到期");
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime endAt = null;
        if ("BAN".equals(type)) {
            int days = dto.getDays() == null ? 7 : dto.getDays();
            if (!BAN_DAYS.contains(days)) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "封禁时长只能是 1/3/7/30 天或永久");
            }
            if (days == 0) {
                if (!Constants.ROLE_ADMIN.equals(UserContext.role())) {
                    throw new BusinessException(ErrorCode.FORBIDDEN, "永久封禁需要 ADMIN 操作");
                }
            } else {
                endAt = now.plusDays(days);
            }
        }

        Punishment p = new Punishment();
        p.setPlayerId(dto.getPlayerId());
        p.setType(type);
        p.setReason(reason);
        p.setStartAt(now);
        p.setEndAt(endAt);
        p.setStatus("ACTIVE");
        p.setRiskTaskId(riskTaskId);
        p.setOperatorId(UserContext.userId());
        punishmentMapper.insert(p);

        if ("BAN".equals(type)) {
            playerMapper.updateStatus(player.getId(), Constants.STATUS_DISABLED, endAt);
        }
        String expiry = "BAN".equals(type)
                ? (endAt == null ? "永久" : endAt.toString().replace('T', ' '))
                : "-";
        notificationService.notifyPlayer(player.getId(), "PUNISH", "处罚通知",
                "您因「" + reason + "」受到 " + type + " 处罚，到期时间：" + expiry + "。如有异议可在工单中提交申诉。",
                p.getId());
        log.info("创建处罚 id={} playerId={} type={} days={} riskTaskId={}",
                p.getId(), p.getPlayerId(), type, dto.getDays(), riskTaskId);
        return p;
    }

    @Override
    @Transactional
    public void revoke(Long id, String reason) {
        if (!Constants.ROLE_ADMIN.equals(UserContext.role())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "撤销处罚需要 ADMIN 操作");
        }
        Punishment p = punishmentMapper.findByIdForUpdate(id);
        if (p == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "处罚不存在");
        }
        if (!"ACTIVE".equals(p.getStatus())) {
            throw new BusinessException(ErrorCode.CONFLICT, "处罚已失效或已撤销，不能重复撤销");
        }
        if (reason == null || reason.trim().isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请填写撤销理由");
        }
        LocalDateTime now = LocalDateTime.now();
        punishmentMapper.revoke(id, UserContext.userId(), reason.trim(), now);
        if ("BAN".equals(p.getType())) {
            // BR-14 保证同一时间只有一条 ACTIVE 处罚，这里解除封禁即可
            Player player = playerMapper.findById(p.getPlayerId());
            if (player != null) {
                playerMapper.updateStatus(player.getId(), Constants.STATUS_ENABLED, null);
            }
        }
        notificationService.notifyPlayer(p.getPlayerId(), "PUNISH", "处罚已撤销",
                "您的处罚 #" + p.getId() + " 已被撤销，原因：" + reason.trim(), p.getId());
        log.info("撤销处罚 id={} playerId={}", id, p.getPlayerId());
    }

    @Override
    public PageResult<PunishmentVO> page(Long playerId, String status, String type, int page, int size) {
        int pageNum = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), Constants.MAX_PAGE_SIZE);
        PageHelper.startPage(pageNum, pageSize);
        List<Punishment> rows = punishmentMapper.page(playerId, trimUpper(status), trimUpper(type));
        PageInfo<Punishment> info = new PageInfo<>(rows);
        List<PunishmentVO> vos = toVos(info.getList());
        return PageResult.of(vos, info.getTotal(), pageNum, pageSize);
    }

    @Override
    public List<PunishmentVO> listByPlayer(Long playerId) {
        return toVos(punishmentMapper.findByPlayer(playerId));
    }

    @Override
    public PunishmentVO detail(Long id) {
        Punishment p = punishmentMapper.findById(id);
        if (p == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "处罚不存在");
        }
        Player player = playerMapper.findById(p.getPlayerId());
        return PunishmentVO.from(p, player);
    }

    @Override
    @Transactional
    public int expireOverdue() {
        return expireOverdueInternal(LocalDateTime.now());
    }

    private int expireOverdueInternal(LocalDateTime now) {
        List<Punishment> overdue = punishmentMapper.findOverdueBans(now);
        int changed = punishmentMapper.expireOverdue(now);
        for (Punishment p : overdue) {
            Player player = playerMapper.findById(p.getPlayerId());
            if (player != null && player.getStatus() != null && player.getStatus() == Constants.STATUS_DISABLED) {
                // 没有其他 ACTIVE 处罚时才解除封禁（BR-14 已保证最多一条）
                playerMapper.updateStatus(player.getId(), Constants.STATUS_ENABLED, null);
                notificationService.notifyPlayer(player.getId(), "PUNISH", "封禁已到期",
                        "您的封禁处罚 #" + p.getId() + " 已到期，账号已恢复正常。", p.getId());
            }
        }
        return changed;
    }

    private List<PunishmentVO> toVos(List<Punishment> rows) {
        Map<Long, Player> cache = new HashMap<>();
        List<PunishmentVO> vos = new ArrayList<>(rows.size());
        for (Punishment p : rows) {
            Player player = cache.computeIfAbsent(p.getPlayerId(), playerMapper::findById);
            vos.add(PunishmentVO.from(p, player));
        }
        return vos;
    }

    private String trimUpper(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim().toUpperCase();
        return t.isEmpty() ? null : t;
    }
}
