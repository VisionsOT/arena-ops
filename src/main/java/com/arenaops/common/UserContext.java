package com.arenaops.common;

/**
 * 会话用户上下文：由 AuthInterceptor 写入、请求结束后清理。
 */
public final class UserContext {

    public static final String KEY = "ARENA_USER";

    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(LoginUser user) {
        HOLDER.set(user);
    }

    public static LoginUser get() {
        return HOLDER.get();
    }

    public static Long userId() {
        LoginUser u = HOLDER.get();
        return u == null ? null : u.getId();
    }

    public static String role() {
        LoginUser u = HOLDER.get();
        return u == null ? null : u.getRole();
    }

    public static boolean isAdmin() {
        return "ADMIN".equals(role());
    }

    public static void clear() {
        HOLDER.remove();
    }

    /**
     * 会话中的轻量用户对象（不含密码）。
     */
    public static class LoginUser {
        private Long id;
        private String username;
        private String nickname;
        private String role;

        public LoginUser() {
        }

        public LoginUser(Long id, String username, String nickname, String role) {
            this.id = id;
            this.username = username;
            this.nickname = nickname;
            this.role = role;
        }

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getNickname() {
            return nickname;
        }

        public void setNickname(String nickname) {
            this.nickname = nickname;
        }

        public String getRole() {
            return role;
        }

        public void setRole(String role) {
            this.role = role;
        }
    }
}
