package com.arenaops.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作日志注解：由 OperationLogAspect 拦截并写入 operation_log。
 * 业务代码不写日志语句，保持解耦。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface OpLog {

    /** 模块，如 PLAYER/RISK/ECONOMY */
    String module();

    /** 动作，如 BAN/REVIEW/SIMULATE */
    String action();

    /** 是否记录请求摘要（默认记录，敏感接口可关闭） */
    boolean recordArgs() default true;
}
