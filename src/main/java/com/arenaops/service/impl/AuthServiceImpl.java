package com.arenaops.service.impl;

import com.arenaops.common.BusinessException;
import com.arenaops.common.Constants;
import com.arenaops.common.ErrorCode;
import com.arenaops.common.UserContext;
import com.arenaops.dto.ChangePasswordDTO;
import com.arenaops.dto.LoginDTO;
import com.arenaops.dto.ProfileDTO;
import com.arenaops.dto.RegisterDTO;
import com.arenaops.entity.SysUser;
import com.arenaops.mapper.SysUserMapper;
import com.arenaops.service.AuthService;
import com.arenaops.vo.UserVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final SysUserMapper sysUserMapper;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public UserVO register(RegisterDTO dto) {
        if (sysUserMapper.countByUsername(dto.getUsername()) > 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "用户名已存在");
        }
        SysUser user = new SysUser();
        user.setUsername(dto.getUsername().trim());
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setNickname(dto.getNickname());
        // 自助注册只允许 PLAYER，管理角色由 ADMIN 分配
        user.setRole(Constants.ROLE_PLAYER);
        user.setStatus(Constants.STATUS_ENABLED);
        user.setPhone(dto.getPhone());
        user.setEmail(dto.getEmail());
        sysUserMapper.insert(user);
        return UserVO.from(sysUserMapper.findById(user.getId()));
    }

    @Override
    public UserVO login(LoginDTO dto) {
        SysUser user = sysUserMapper.findByUsername(dto.getUsername());
        if (user == null || !passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            // 统一提示，避免用户名枚举
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户名或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != Constants.STATUS_ENABLED) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "账号已被禁用，请联系管理员");
        }
        sysUserMapper.updateLastLogin(user.getId());
        user.setLastLoginAt(java.time.LocalDateTime.now());
        return UserVO.from(user);
    }

    @Override
    public UserVO current() {
        Long id = UserContext.userId();
        if (id == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "请先登录");
        }
        SysUser user = sysUserMapper.findById(id);
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户不存在");
        }
        return UserVO.from(user);
    }

    @Override
    public void updateProfile(ProfileDTO dto) {
        Long id = UserContext.userId();
        sysUserMapper.updateProfile(id, dto.getNickname(), dto.getPhone(), dto.getEmail());
    }

    @Override
    public void changePassword(ChangePasswordDTO dto) {
        Long id = UserContext.userId();
        SysUser user = sysUserMapper.findById(id);
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户不存在");
        }
        if (!passwordEncoder.matches(dto.getOldPassword(), user.getPassword())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "原密码不正确");
        }
        if (dto.getOldPassword().equals(dto.getNewPassword())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "新密码不能与原密码相同");
        }
        sysUserMapper.updatePassword(id, passwordEncoder.encode(dto.getNewPassword()));
    }
}
