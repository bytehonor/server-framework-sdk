package com.bytehonor.sdk.framework.server.web.feign;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.mock.env.MockEnvironment;

import com.bytehonor.sdk.framework.server.context.ServerContext;
import com.bytehonor.sdk.framework.server.web.constant.ServerFeignConstants;

import feign.RequestTemplate;

/**
 * Feign 请求拦截器测试：节点上下文未初始化时不附加；初始化后附加调用方节点标识 X-Server。
 * <p>
 * ServerContext 是静态单例且没有重置方法，所以用 @Order 固定顺序：先测未初始化，再测初始化后。
 * </p>
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class FeignRequestInterceptorTest {

    @Test
    @Order(1)
    public void applyShouldSkipWhenServerIdEmpty() {
        RequestTemplate template = new RequestTemplate();
        new FeignRequestInterceptor().apply(template);

        assertNull(template.headers().get(ServerFeignConstants.X_SERVER));
    }

    @Test
    @Order(2)
    public void applyShouldAddServerHeader() {
        MockEnvironment env = new MockEnvironment();
        env.setProperty("spring.application.name", "demo-server");
        env.setProperty("server.port", "8080");
        ServerContext.init(env);

        RequestTemplate template = new RequestTemplate();
        new FeignRequestInterceptor().apply(template);

        assertEquals("demo-server-8080", template.headers().get(ServerFeignConstants.X_SERVER).iterator().next());
    }
}
