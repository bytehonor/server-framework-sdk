package com.bytehonor.sdk.framework.server.web.request;

import com.bytehonor.sdk.concept.applet.constant.OauthConstants;
import com.bytehonor.sdk.framework.lang.core.StringKit;
import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.server.web.constant.ServerFeignConstants;

import jakarta.servlet.http.HttpServletRequest;

public class RequestSession {

    public static String getTerminal(HttpServletRequest request) {
        Tools.requireNonNull(request, "request");
        String terminal = request.getHeader(OauthConstants.REQUEST_TERMINAL);
        if (StringKit.isEmpty(terminal)) {
            terminal = "browser";
        }
        return terminal;
    }

    /**
     * 获取客户端真实 IP。
     * <p>
     * 优先读取 {@code Request-Ip} 头：由网关 nginx 注入（{@code proxy_set_header Request-Ip $remote_addr}），
     * nginx 会覆盖客户端自带的同名头，不可伪造；无该头时（本地调试、内网直连）回退
     * {@link HttpServletRequest#getRemoteAddr()}。不使用 {@code X-Forwarded-For}（其值可被客户端污染）。
     * </p>
     * <p>
     * 安全前提：server / gateway 端口只对内网开放，外部流量只能经网关 nginx 进入。
     * </p>
     *
     * @param request HTTP 请求
     * @return 客户端 IP
     */
    public static String getIp(HttpServletRequest request) {
        Tools.requireNonNull(request, "request");
        String ip = request.getHeader(OauthConstants.REQUEST_IP);
        if (StringKit.isEmpty(ip)) {
            ip = request.getRemoteAddr();
        }
        return ip;
    }

    public static String getUuid(HttpServletRequest request) {
        Tools.requireNonNull(request, "request");
        return request.getHeader(OauthConstants.REQUEST_UUID);
    }

    public static String getServer(HttpServletRequest request) {
        Tools.requireNonNull(request, "request");
        return request.getHeader(ServerFeignConstants.X_SERVER);
    }
}
