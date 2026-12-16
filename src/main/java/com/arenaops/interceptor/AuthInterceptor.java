package com.arenaops.interceptor;

import com.arenaops.annotation.RequireRole;
import com.arenaops.common.Constants;
import com.arenaops.common.ErrorCode;
import com.arenaops.common.Result;
import com.arenaops.common.UserContext;
import com.arenaops.entity.SysUser;
import com.arenaops.mapper.SysUserMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * 登录校验 + 角色校验（服务端强制，前端隐藏菜单只是体验优化）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {

    private final SysUserMapper sysUserMapper;
    private final ObjectMapper objectMapper;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }
        HandlerMethod hm = (HandlerMethod) handler;

        HttpSession session = request.getSession(false);
        if (session == null) {
            return reject(response, ErrorCode.UNAUTHORIZED, "请先登录");
        }
        UserContext.LoginUser loginUser = (UserContext.LoginUser) session.getAttribute(UserContext.KEY);
        if (loginUser == null) {
            return reject(response, ErrorCode.UNAUTHORIZED, "请先登录");
        }

        // 禁用账号即时失效（课程要求：禁用账号被拦截并清除会话）
        SysUser dbUser = sysUserMapper.findById(loginUser.getId());
        if (dbUser == null || dbUser.getStatus() == null || dbUser.getStatus() != Constants.STATUS_ENABLED) {
            session.invalidate();
            return reject(response, ErrorCode.UNAUTHORIZED, "账号已被禁用，请联系管理员");
        }
        // 角色以数据库为准，避免会话中的旧角色越权
        loginUser.setRole(dbUser.getRole());
        loginUser.setNickname(dbUser.getNickname());

        RequireRole rr = hm.getMethodAnnotation(RequireRole.class);
        if (rr == null) {
            rr = hm.getBeanType().getAnnotation(RequireRole.class);
        }
        if (rr != null) {
            boolean allowed = Arrays.asList(rr.value()).contains(dbUser.getRole());
            if (!allowed) {
                log.warn("越权访问 userId={} role={} uri={}", dbUser.getId(), dbUser.getRole(), request.getRequestURI());
                return reject(response, ErrorCode.FORBIDDEN, "无权访问该功能");
            }
        }

        UserContext.set(loginUser);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.clear();
    }

    private boolean reject(HttpServletResponse response, ErrorCode code, String message) throws Exception {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(Result.fail(code, message)));
        return false;
    }
}
