package com.arenaops.config;

import com.arenaops.common.Constants;
import com.arenaops.entity.SysUser;
import com.arenaops.mapper.PlayerMapper;
import com.arenaops.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 默认账号初始化（幂等）：
 * 不在 SQL 里写死 BCrypt 密文（不同机器散列不同），改由启动时创建。
 * 已存在同名账号则跳过，绝不覆盖用户改过的密码。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements ApplicationRunner {

    private final SysUserMapper sysUserMapper;
    private final PlayerMapper playerMapper;
    private final PasswordEncoder passwordEncoder;

    /** 演示账号 player01 绑定的玩家（数据集中玩家 2 为 AIMBOT 作弊样本，便于走通申诉闭环） */
    private static final long DEMO_PLAYER_ID = 2L;

    @Value("${arenaops.init-default-accounts:true}")
    private boolean enabled;

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            return;
        }
        createIfAbsent("admin", "Admin@123", "系统管理员", Constants.ROLE_ADMIN);
        createIfAbsent("analyst01", "An@123456", "风控分析员", Constants.ROLE_ANALYST);
        createIfAbsent("gm01", "Gm@123456", "运营客服", Constants.ROLE_OPERATOR);
        createIfAbsent("player01", "Pl@123456", "测试玩家", Constants.ROLE_PLAYER);
        bindDemoPlayerIfAbsent();
    }

    /** 幂等：dataset 已导入时，把默认玩家账号绑定到演示玩家（已有绑定的不覆盖） */
    private void bindDemoPlayerIfAbsent() {
        try {
            SysUser playerUser = sysUserMapper.findByUsername("player01");
            if (playerUser == null || playerUser.getPlayerId() != null) {
                return;
            }
            if (playerMapper.findById(DEMO_PLAYER_ID) == null) {
                return;
            }
            sysUserMapper.updatePlayerId(playerUser.getId(), DEMO_PLAYER_ID);
            log.info("已将默认玩家账号 player01 绑定到玩家 {}（用于我的战绩/申诉/通知演示）", DEMO_PLAYER_ID);
        } catch (Exception e) {
            log.warn("默认玩家账号绑定跳过：{}", e.getMessage());
        }
    }

    private void createIfAbsent(String username, String rawPassword, String nickname, String role) {
        try {
            if (sysUserMapper.countByUsername(username) > 0) {
                return;
            }
            SysUser user = new SysUser();
            user.setUsername(username);
            user.setPassword(passwordEncoder.encode(rawPassword));
            user.setNickname(nickname);
            user.setRole(role);
            user.setStatus(Constants.STATUS_ENABLED);
            sysUserMapper.insert(user);
            log.info("已创建默认账号：{}（角色 {}），请首次登录后修改密码", username, role);
        } catch (Exception e) {
            log.warn("默认账号 {} 初始化跳过：{}", username, e.getMessage());
        }
    }
}
