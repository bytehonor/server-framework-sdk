package com.bytehonor.sdk.framework.server.env;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Collections;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

/**
 * 默认属性提供者测试：默认关闭静态资源映射，且应用自身配置可以覆盖。
 */
public class ServerDefaultsEnvironmentPostProcessorTest {

    @Test
    public void defaultsShouldDisableStaticResourceMappings() {
        StandardEnvironment env = new StandardEnvironment();

        new ServerDefaultsEnvironmentPostProcessor().postProcessEnvironment(env, null);

        assertEquals("false", env.getProperty("spring.web.resources.add-mappings"));
    }

    @Test
    public void applicationConfigShouldOverrideDefaults() {
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("test-app",
                Collections.singletonMap("spring.web.resources.add-mappings", "true")));

        new ServerDefaultsEnvironmentPostProcessor().postProcessEnvironment(env, null);

        assertEquals("true", env.getProperty("spring.web.resources.add-mappings"));
    }
}
