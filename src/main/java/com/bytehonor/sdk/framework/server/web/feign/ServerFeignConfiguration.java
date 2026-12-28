package com.bytehonor.sdk.framework.server.web.feign;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Feign 相关自动装配，默认注入请求拦截器（附加 X-Server 调用方节点标识）。
 * <p>
 * 仅在 classpath 存在 Feign（feign.RequestInterceptor）时生效，未引入 OpenFeign 的 server 自动跳过。
 * </p>
 * 
 * @author lijianqiang
 */
@Configuration
@ConditionalOnWebApplication
@ConditionalOnClass(name = "feign.RequestInterceptor")
public class ServerFeignConfiguration {

    private static final Logger LOG = LoggerFactory.getLogger(ServerFeignConfiguration.class);

    /**
     * 注册 Feign 请求拦截器。
     * 
     * @return Feign 请求拦截器
     */
    @Bean
    @ConditionalOnMissingBean(value = FeignRequestInterceptor.class)
    FeignRequestInterceptor feignRequestInterceptor() {
        LOG.info("[Bytehonor] FeignRequestInterceptor");
        return new FeignRequestInterceptor();
    }
}
