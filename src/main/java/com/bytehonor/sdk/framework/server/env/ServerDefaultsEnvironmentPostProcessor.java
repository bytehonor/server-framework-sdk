package com.bytehonor.sdk.framework.server.env;

import java.util.Collections;
import java.util.Map;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * 为引入 server-framework-sdk 的 server 提供最低优先级的默认配置，应用自身配置可覆盖。
 * <p>
 * 当前默认：{@code spring.web.resources.add-mappings=false}（关闭静态资源映射）。
 * 放在 EnvironmentPostProcessor 而不是 jar 内 application.properties：应用自己的
 * application.properties 会遮蔽 jar 内同名文件，导致库内默认配置不生效。
 * </p>
 * 
 * @author lijianqiang
 */
public class ServerDefaultsEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    private static final String SOURCE_NAME = "bytehonor-server-defaults";

    private static final String ADD_MAPPINGS = "spring.web.resources.add-mappings";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Map<String, Object> defaults = Collections.singletonMap(ADD_MAPPINGS, "false");
        environment.getPropertySources().addLast(new MapPropertySource(SOURCE_NAME, defaults));
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
