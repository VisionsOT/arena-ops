package com.arenaops.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 站内通知（notification）。
 */
@Data
public class Notification {

    private Long id;
    private Long userId;
    private String type;
    private String title;
    private String content;
    private Long relatedId;
    private Integer isRead;
    private LocalDateTime createdAt;
}
