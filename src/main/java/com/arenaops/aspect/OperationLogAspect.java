package com.arenaops.aspect;

import com.arenaops.annotation.OpLog;
import com.arenaops.common.UserContext;
import com.arenaops.entity.OperationLog;
import com.arenaops.mapper.OperationLogMapper;
import com.arenaops.util.IpUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.servlet.http.HttpServletRequest;
import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * 操作日志切面：业务方法加 @OpLog 即自动入库，业务代码与日志解耦。
 * 安全：不记录密码等敏感参数（按类型名过滤）。
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class OperationLogAspect {

    private static final String[] SENSITIVE_TYPES = {"LoginDTO", "RegisterDTO", "ChangePasswordDTO"};

    private final OperationLogMapper operationLogMapper;

    @Around("@annotation(opLog)")
    public Object around(ProceedingJoinPoint pjp, OpLog opLog) throws Throwable {
        long start = System.currentTimeMillis();
        try {
            return pjp.proceed();
        } finally {
            try {
                save(pjp, opLog, (int) (System.currentTimeMillis() - start));
            } catch (Exception e) {
                // 日志失败不影响主流程
                log.warn("操作日志写入失败: {}", e.getMessage());
            }
        }
    }

    private void save(ProceedingJoinPoint pjp, OpLog opLog, int costMs) {
        OperationLog record = new OperationLog();
        record.setModule(opLog.module());
        record.setAction(opLog.action());
        record.setCostMs(costMs);
        record.setUserId(UserContext.userId());
        record.setUsername(UserContext.get() == null ? null : UserContext.get().getUsername());
        record.setDetail(buildDetail(pjp, opLog));
        record.setIp(currentIp());
        operationLogMapper.insert(record);
    }

    private String buildDetail(ProceedingJoinPoint pjp, OpLog opLog) {
        if (!opLog.recordArgs()) {
            return null;
        }
        MethodSignature sig = (MethodSignature) pjp.getSignature();
        Class<?>[] types = sig.getParameterTypes();
        for (Class<?> t : types) {
            for (String s : SENSITIVE_TYPES) {
                if (t.getSimpleName().equals(s)) {
                    return "已省略敏感参数";
                }
            }
        }
        Object[] args = pjp.getArgs();
        String detail = Arrays.stream(args)
                .filter(a -> a != null && !(a instanceof HttpServletRequest))
                .map(String::valueOf)
                .collect(Collectors.joining(","));
        if (detail.length() > 400) {
            detail = detail.substring(0, 400) + "...";
        }
        return detail.isEmpty() ? null : detail;
    }

    private String currentIp() {
        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attrs == null) {
            return null;
        }
        HttpServletRequest request = attrs.getRequest();
        return IpUtil.getIp(request);
    }
}
