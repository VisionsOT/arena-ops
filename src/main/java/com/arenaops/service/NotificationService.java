package com.arenaops.service;

import com.arenaops.common.Constants;
import com.arenaops.common.PageResult;
import com.arenaops.entity.Notification;
import com.arenaops.entity.SysUser;
import com.arenaops.mapper.NotificationMapper;
import com.arenaops.mapper.SysUserMapper;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 站内通知：玩家通知通过 sys_user.player_id 绑定投递；未绑定玩家的账号会跳过（记录日志，不阻断主流程）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationMapper notificationMapper;
    private final SysUserMapper sysUserMapper;

    public void notifyUser(Long userId, String type, String title, String content, Long relatedId) {
        if (userId == null) {
            return;
        }
        try {
            Notification n = new Notification();
            n.setUserId(userId);
            n.setType(type);
            n.setTitle(truncate(title, 100));
            n.setContent(truncate(content, 500));
            n.setRelatedId(relatedId);
            n.setIsRead(0);
            notificationMapper.insert(n);
        } catch (Exception e) {
            log.warn("通知写入失败 userId={} type={}: {}", userId, type, e.getMessage());
        }
    }

    /** 给玩家绑定的账号发通知；找不到绑定账号时安全跳过。 */
    public Long notifyPlayer(Long playerId, String type, String title, String content, Long relatedId) {
        if (playerId == null) {
            return null;
        }
        SysUser user = sysUserMapper.findByPlayerId(playerId);
        if (user == null) {
            log.info("玩家 {} 无绑定账号，跳过站内通知（{}）", playerId, title);
            return null;
        }
        notifyUser(user.getId(), type, title, content, relatedId);
        return user.getId();
    }

    public PageResult<Notification> page(Long userId, Integer isRead, int page, int size) {
        int pageNum = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), Constants.MAX_PAGE_SIZE);
        PageHelper.startPage(pageNum, pageSize);
        List<Notification> rows = notificationMapper.page(userId, isRead);
        PageInfo<Notification> info = new PageInfo<>(rows);
        return PageResult.of(info.getList(), info.getTotal(), pageNum, pageSize);
    }

    public void markRead(Long id, Long userId) {
        notificationMapper.markRead(id, userId);
    }

    public void markAllRead(Long userId) {
        notificationMapper.markAllRead(userId);
    }

    public int countUnread(Long userId) {
        return notificationMapper.countUnread(userId);
    }

    private String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }
}
