package com.bytehonor.sdk.framework.server.web.request;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

/**
 * 取值门面测试：重点在「缺失时给什么」与「非法值怎么兜底」。
 * <p>
 * 这两件事决定了业务侧是否需要自己判空、自己 try-catch；一旦行为回退，会以 NPE 或
 * 数字格式异常的形式散落到各个 controller 里。
 * </p>
 */
public class RequestGetterTest {

    private MockHttpServletRequest request(String key, String value) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (key != null && value != null) {
            request.addParameter(key, value);
        }
        return request;
    }

    @Test
    public void requiredShouldReturnValueWhenPresent() {
        assertEquals("abc", RequestGetter.required(request("name", "abc"), "name"));
    }

    @Test
    public void requiredShouldThrowWhenMissing() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> RequestGetter.required(new MockHttpServletRequest(), "name"));
        assertEquals("missing parameter: name", error.getMessage());
    }

    @Test
    public void typedRequiredShouldThrowWhenMissing() {
        MockHttpServletRequest request = new MockHttpServletRequest();

        assertThrows(IllegalArgumentException.class, () -> RequestGetter.integerRequired(request, "age"));
        assertThrows(IllegalArgumentException.class, () -> RequestGetter.longRequired(request, "at"));
        assertThrows(IllegalArgumentException.class, () -> RequestGetter.booleanRequired(request, "flag"));
    }

    @Test
    public void optionalShouldReturnNullWhenMissing() {
        assertNull(RequestGetter.optional(new MockHttpServletRequest(), "name"));
    }

    @Test
    public void optionalShouldReturnDefaultWhenMissing() {
        assertEquals("def", RequestGetter.optional(new MockHttpServletRequest(), "name", "def"));
    }

    @Test
    public void optionalShouldIgnoreDefaultWhenPresent() {
        assertEquals("abc", RequestGetter.optional(request("name", "abc"), "name", "def"));
    }

    @Test
    public void integerOptionalShouldFallbackOnIllegalValue() {
        // 非法值不能抛异常，否则一个坏参数会让整条接口 500
        assertEquals(Integer.valueOf(7), RequestGetter.integerOptional(request("count", "abc"), "count", 7));
    }

    @Test
    public void longRequiredShouldParseNumericValue() {
        assertEquals(Long.valueOf(1700000000000L), RequestGetter.longRequired(request("at", "1700000000000"), "at"));
    }

    @Test
    public void booleanOptionalShouldParseTrue() {
        assertTrue(RequestGetter.booleanOptional(request("flag", "true"), "flag"));
    }

    @Test
    public void booleanOptionalShouldFallbackWhenMissing() {
        assertEquals(Boolean.FALSE, RequestGetter.booleanOptional(new MockHttpServletRequest(), "flag", false));
    }

    @Test
    public void mapShouldCarryAllParameters() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addParameter("a", "1");
        request.addParameter("b", "2");

        Map<String, String> map = RequestGetter.map(request).map();

        assertEquals(2, map.size());
        assertEquals("1", map.get("a"));
        assertEquals("2", map.get("b"));
    }
}
