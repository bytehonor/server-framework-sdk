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
