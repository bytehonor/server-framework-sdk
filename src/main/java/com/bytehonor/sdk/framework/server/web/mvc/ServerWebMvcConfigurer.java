package com.bytehonor.sdk.framework.server.web.mvc;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 服务端 WebMvc 基础配置。
 * <p>
 * 注意：不要覆写 configureMessageConverters(List&lt;HttpMessageConverter&lt;?&gt;&gt;)。
 * WebMvcConfigurationSupport#getMessageConverters() 的判定是“列表为空才注册默认转换器集合”，
 * 一旦向该 List 添加任意转换器（哪怕只是想调整顺序），
 * ByteArrayHttpMessageConverter、StringHttpMessageConverter、FormHttpMessageConverter
 * 以及 XML、Resource 等默认转换器都不会被注册，后果是：
 * <ul>
 * <li>text/xml、text/plain 等非 JSON 请求体无法绑定 @RequestBody String，抛
 * HttpMediaTypeNotSupportedException（微信公众号推送即属此类）；</li>
 * <li>String / byte[] 响应在非 JSON 媒体类型下无法写出，抛 HttpMediaTypeNotAcceptableException；</li>
 * <li>Boot 的 ServerHttpMessageConvertersCustomizer（spring.jackson.* 配置）被绕过，MVC 实际不生效。</li>
 * </ul>
 * 需要定制转换器时，请改用 Spring 7 的
 * configureMessageConverters(HttpMessageConverters.ServerBuilder) 通道。
 *
 * @author lijianqiang
 *
 */
@Configuration(proxyBeanMethods = false)
public class ServerWebMvcConfigurer implements WebMvcConfigurer {

    /**
     * 添加处理程序以提供来自 Web 应用程序根目录、类路径等特定位置的静态资源，例如图像、js 和 css 文件。
     *
     * @param registry
     */
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/favicon.ico").addResourceLocations("classpath:/static/");
    }
}
