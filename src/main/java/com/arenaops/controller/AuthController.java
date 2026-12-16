package com.arenaops.controller;

import com.arenaops.annotation.OpLog;
import com.arenaops.common.Constants;
import com.arenaops.common.Result;
import com.arenaops.common.UserContext;
import com.arenaops.dto.ChangePasswordDTO;
import com.arenaops.dto.LoginDTO;
import com.arenaops.dto.ProfileDTO;
import com.arenaops.dto.RegisterDTO;
import com.arenaops.service.AuthService;
import com.arenaops.vo.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpSession;
import javax.validation.Valid;

/**
 * 认证相关接口（登录/注册放行，其余需登录）
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Validated
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    @OpLog(module = "AUTH", action = "REGISTER", recordArgs = false)
    public Result<UserVO> register(@Valid @RequestBody RegisterDTO dto) {
        return Result.ok(authService.register(dto));
    }

    @PostMapping("/login")
    @OpLog(module = "AUTH", action = "LOGIN", recordArgs = false)
    public Result<UserVO> login(@Valid @RequestBody LoginDTO dto, HttpSession session) {
        UserVO vo = authService.login(dto);
        session.setAttribute(UserContext.KEY,
                new UserContext.LoginUser(vo.getId(), vo.getUsername(), vo.getNickname(), vo.getRole()));
        session.setMaxInactiveInterval(120 * 60);
        return Result.ok(vo);
    }

    @PostMapping("/logout")
    @OpLog(module = "AUTH", action = "LOGOUT", recordArgs = false)
    public Result<Void> logout(HttpSession session) {
        session.invalidate();
        return Result.ok();
    }

    @GetMapping("/me")
    public Result<UserVO> me() {
        return Result.ok(authService.current());
    }

    @PutMapping("/profile")
    @OpLog(module = "AUTH", action = "UPDATE_PROFILE")
    public Result<Void> updateProfile(@Valid @RequestBody ProfileDTO dto) {
        authService.updateProfile(dto);
        return Result.ok();
    }

    @PutMapping("/password")
    @OpLog(module = "AUTH", action = "CHANGE_PASSWORD", recordArgs = false)
    public Result<Void> changePassword(@Valid @RequestBody ChangePasswordDTO dto) {
        authService.changePassword(dto);
        return Result.ok();
    }

    /**
     * 可选角色清单（前端下拉用）
     */
    @GetMapping("/roles")
    public Result<String[]> roles() {
        return Result.ok(Constants.ALL_ROLES);
    }
}
