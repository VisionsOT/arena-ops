package com.arenaops.vo;

import com.arenaops.entity.SysUser;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户视图：永不包含密码字段。
 */
@Data
public class UserVO {

    private Long id;
    private String username;
    private String nickname;
    private String role;
    private Integer status;
    private String phone;
    private String email;
    /** 关联玩家 ID（仅 PLAYER 角色有值） */
    private Long playerId;
    private LocalDateTime lastLoginAt;
    private LocalDateTime createdAt;

    public static UserVO from(SysUser u) {
        if (u == null) {
            return null;
        }
        UserVO vo = new UserVO();
        vo.id = u.getId();
        vo.username = u.getUsername();
        vo.nickname = u.getNickname();
        vo.role = u.getRole();
        vo.status = u.getStatus();
        vo.phone = u.getPhone();
        vo.email = u.getEmail();
        vo.playerId = u.getPlayerId();
        vo.lastLoginAt = u.getLastLoginAt();
        vo.createdAt = u.getCreatedAt();
        return vo;
    }
}
