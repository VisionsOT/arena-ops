package com.arenaops.common;

/**
 * 全局常量
 */
public final class Constants {

    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_ANALYST = "ANALYST";
    public static final String ROLE_OPERATOR = "OPERATOR";
    public static final String ROLE_PLAYER = "PLAYER";

    public static final String[] ALL_ROLES = {ROLE_ADMIN, ROLE_ANALYST, ROLE_OPERATOR, ROLE_PLAYER};
    /** 管理侧角色（非 PLAYER） */
    public static final String[] STAFF_ROLES = {ROLE_ADMIN, ROLE_ANALYST, ROLE_OPERATOR};

    public static final int STATUS_ENABLED = 1;
    public static final int STATUS_DISABLED = 0;

    /** 分页上限，防恶意大页 */
    public static final int MAX_PAGE_SIZE = 100;

    private Constants() {
    }
}
