package com.bytehonor.sdk.framework.server.web.request;

import java.util.Enumeration;

import com.bytehonor.sdk.framework.lang.core.BooleanKit;
import com.bytehonor.sdk.framework.lang.core.IntegerKit;
import com.bytehonor.sdk.framework.lang.core.LongKit;
import com.bytehonor.sdk.framework.lang.core.Tools;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 请求参数取值：把 {@link HttpServletRequest} 上的字符串参数转成原子值。
 * <p>
 * 只负责「取与转」，不判断业务含义：
 * </p>
 * <ul>
 * <li>取值缺失时 {@code Optional} 系列返回默认值或 {@code null}，{@code Required} 系列直接抛错；</li>
 * <li>不做列名白名单校验——那是 {@link RequestFilter} 的职责；</li>
 * <li>不处理分页语义——分页见 {@link RequestPager}。</li>
 * </ul>
 *
 * @author lijianqiang
 */
public final class RequestGetter {

    private RequestGetter() {
    }

    /**
     * 把请求参数原样收进有序容器。
     *
     * @param request 请求
     * @return 参数容器
     */
    public static RequestParamMap map(HttpServletRequest request) {
        Tools.requireNonNull(request, "request");
        RequestParamMap map = new RequestParamMap();

        Enumeration<String> names = request.getParameterNames();
        while (names.hasMoreElements()) {
            String key = names.nextElement();
            map.put(key, request.getParameter(key));
        }

        return map;
    }

    /**
     * @param request 请求
     * @param key 参数名
     * @return 参数值，缺失时返回 null
     */
    public static String optional(HttpServletRequest request, String key) {
        Tools.requireNonNull(request, "request");
        Tools.requireNonNull(key, "key");
        return request.getParameter(key);
    }

    /**
     * @param request 请求
     * @param key 参数名
     * @param def 缺失时的默认值
     * @return 参数值
     */
    public static String optional(HttpServletRequest request, String key, String def) {
        String val = optional(request, key);
        return val != null ? val : def;
    }

    /**
     * @param request 请求
     * @param key 参数名
     * @return 参数值，缺失时抛 IllegalArgumentException
     */
    public static String required(HttpServletRequest request, String key) {
        return requiredValue(optional(request, key), key);
    }

    private static <T> T requiredValue(T value, String key) {
        if (value == null) {
            throw new IllegalArgumentException("missing parameter: " + key);
        }
        return value;
    }

    /**
     * @param request 请求
     * @param key 参数名
     * @return 参数值，缺失时返回 null
     */
    public static Integer integerOptional(HttpServletRequest request, String key) {
        return integerOptional(request, key, null);
    }

    /**
     * @param request 请求
     * @param key 参数名
     * @param def 缺失时的默认值
     * @return 参数值
     */
    public static Integer integerOptional(HttpServletRequest request, String key, Integer def) {
        return IntegerKit.optional(optional(request, key), def);
    }

    /**
     * @param request 请求
     * @param key 参数名
     * @return 参数值，缺失时抛 IllegalArgumentException
     */
    public static Integer integerRequired(HttpServletRequest request, String key) {
        return requiredValue(integerOptional(request, key), key);
    }

    /**
     * @param request 请求
     * @param key 参数名
     * @return 参数值，缺失时返回 null
     */
    public static Long longOptional(HttpServletRequest request, String key) {
        return longOptional(request, key, null);
    }

    /**
     * @param request 请求
     * @param key 参数名
     * @param def 缺失时的默认值
     * @return 参数值
     */
    public static Long longOptional(HttpServletRequest request, String key, Long def) {
        return LongKit.optional(optional(request, key), def);
    }

    /**
     * @param request 请求
     * @param key 参数名
     * @return 参数值，缺失时抛 IllegalArgumentException
     */
    public static Long longRequired(HttpServletRequest request, String key) {
        return requiredValue(longOptional(request, key, null), key);
    }

    /**
     * @param request 请求
     * @param key 参数名
     * @return 参数值，缺失时返回 null
     */
    public static Boolean booleanOptional(HttpServletRequest request, String key) {
        return booleanOptional(request, key, null);
    }

    /**
     * @param request 请求
     * @param key 参数名
     * @param def 缺失时的默认值
     * @return 参数值
     */
    public static Boolean booleanOptional(HttpServletRequest request, String key, Boolean def) {
        return BooleanKit.optional(optional(request, key), def);
    }

    /**
     * @param request 请求
     * @param key 参数名
     * @return 参数值，缺失时抛 IllegalArgumentException
     */
    public static Boolean booleanRequired(HttpServletRequest request, String key) {
        return requiredValue(booleanOptional(request, key, null), key);
    }
}
