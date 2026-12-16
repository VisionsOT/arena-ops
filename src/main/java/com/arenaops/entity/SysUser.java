package com.arenaops.entity;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 后台账号（对应 sys_user）
 */
@Data
public class SysUser {

    private Long id;
    private String username;
    private String password;
    private String nickname;
    private String role;
    private Integer status;
    private String phone;
    private String email;
    /** 关联玩家 ID（PLAYER 角色）：用于我的战绩 / 我的处罚 / 通知 */
    private Long playerId;
    private LocalDateTime lastLoginAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
