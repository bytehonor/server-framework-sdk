package com.bytehonor.sdk.framework.server.web.advisor;

import org.springframework.http.converter.GenericHttpMessageConverter;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.SmartHttpMessageConverter;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpResponse;

/**
 * 响应包装 Advice 的公共判定。
 *
 * @author lijianqiang
 */
final class AdvisorSupport {

    private AdvisorSupport() {
    }

    /**
     * 只有能写出任意对象类型的转换器（JSON 家族）才适合把返回体替换成 {@code JsonResponse}。
     * <p>
     * Spring 7 中 Jackson 转换器实现 {@link SmartHttpMessageConverter}；通用转换器实现
     * {@link GenericHttpMessageConverter}；而 {@code StringHttpMessageConverter}、
     * {@code ByteArrayHttpMessageConverter}、{@code ResourceHttpMessageConverter} 等只继承
     * {@code AbstractHttpMessageConverter}，若被替换成 {@code JsonResponse} 会在写出阶段强转失败。
     * </p>
     *
     * @param converterType 选中的消息转换器类型
     * @return true 表示可以包装
     */
    static boolean isJsonConverter(Class<? extends HttpMessageConverter<?>> converterType) {
        if (converterType == null) {
            return false;
        }
        return SmartHttpMessageConverter.class.isAssignableFrom(converterType)
                || GenericHttpMessageConverter.class.isAssignableFrom(converterType);
    }

    /**
     * 读取当前响应状态码（Servlet 环境）；无法读取时按 200 处理。
     *
     * @param response 响应
     * @return HTTP 状态码
     */
    static int statusCode(ServerHttpResponse response) {
        if (response instanceof ServletServerHttpResponse) {
            return ((ServletServerHttpResponse) response).getServletResponse().getStatus();
        }
        return 200;
    }
}
