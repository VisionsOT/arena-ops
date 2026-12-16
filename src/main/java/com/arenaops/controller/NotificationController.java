package com.arenaops.controller;

import com.arenaops.annotation.OpLog;
import com.arenaops.common.PageResult;
import com.arenaops.common.Result;
import com.arenaops.common.UserContext;
import com.arenaops.entity.Notification;
import com.arenaops.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 站内通知（登录用户只能看自己的）。
 */
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    public Result<PageResult<Notification>> page(
            @RequestParam(required = false) Integer isRead,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.ok(notificationService.page(UserContext.userId(), isRead, page, size));
    }

    @GetMapping("/unread-count")
    public Result<Map<String, Object>> unreadCount() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("count", notificationService.countUnread(UserContext.userId()));
        return Result.ok(data);
    }

    @PutMapping("/{id}/read")
    @OpLog(module = "NOTIFICATION", action = "READ", recordArgs = false)
    public Result<Void> read(@PathVariable Long id) {
        notificationService.markRead(id, UserContext.userId());
        return Result.ok();
    }

    @PutMapping("/read-all")
    @OpLog(module = "NOTIFICATION", action = "READ_ALL", recordArgs = false)
    public Result<Void> readAll() {
        notificationService.markAllRead(UserContext.userId());
        return Result.ok();
    }
}
