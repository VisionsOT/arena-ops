package com.arenaops.util;

import javax.servlet.http.HttpServletRequest;

/**
 * 客户端 IP 提取：兼容反向代理（Nginx）场景。
 */
public final class IpUtil {

    private IpUtil() {
    }

    public static String getIp(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String[] headers = {"X-Forwarded-For", "X-Real-IP", "Proxy-Client-IP", "WL-Proxy-Client-IP"};
        for (String h : headers) {
            String v = request.getHeader(h);
            if (v != null && !v.isEmpty() && !"unknown".equalsIgnoreCase(v)) {
                int idx = v.indexOf(',');
                String ip = idx > 0 ? v.substring(0, idx) : v;
                return ip.trim();
            }
        }
        return request.getRemoteAddr();
    }
}
