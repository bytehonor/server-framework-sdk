package com.bytehonor.sdk.framework.server;

import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;

import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.server.context.ApplicationContextHolder;
import com.bytehonor.sdk.framework.server.context.ServerContext;

/**
 * @author lijianqiang
 *
 */
public final class SpringServer {

    public static <T> T bean(Class<T> requiredType) {
        Tools.requireNonNull(requiredType, "requiredType");

        return ApplicationContextHolder.getBean(requiredType);
    }

    public static String id() {
        return ServerContext.self().getId();
    }

    public static String ip() {
        return ServerContext.self().getIp();
    }

    public static String name() {
        return ServerContext.self().getName();
    }

    public static int port() {
        return ServerContext.self().getPort();
    }

    public static String property(String key) {
        Tools.requireNonNull(key, "key");

        return ServerContext.self().getEnv().getProperty(key);
    }

    public static void init(ConfigurableApplicationContext context) {
        ApplicationContextHolder.setContext(context);
        ServerContext.init(ApplicationContextHolder.getBean(Environment.class));
    }
}
