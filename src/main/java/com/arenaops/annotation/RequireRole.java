package com.arenaops.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 角色校验注解：标注在方法或类上，由 AuthInterceptor 在服务端强制校验。
 * 例：@RequireRole({"ADMIN","OPERATOR"})
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireRole {

    /** 允许的角色，任一匹配即通过 */
    String[] value();
}
