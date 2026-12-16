package com.arenaops.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 操作日志（对应 operation_log）
 */
@Data
public class OperationLog {

    private Long id;
    private Long userId;
    private String username;
    private String module;
    private String action;
    private String detail;
    private String ip;
    private Integer costMs;
    private LocalDateTime createdAt;
}
