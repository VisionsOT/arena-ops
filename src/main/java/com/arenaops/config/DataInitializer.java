package com.arenaops.config;

import com.arenaops.common.Constants;
import com.arenaops.entity.SysUser;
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
    private final PasswordEncoder passwordEncoder;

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
