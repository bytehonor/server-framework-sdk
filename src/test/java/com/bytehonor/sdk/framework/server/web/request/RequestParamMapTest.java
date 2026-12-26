package com.bytehonor.sdk.framework.server.web.request;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 参数容器测试：保留插入顺序、类型一律落成字符串、缺失与空串要能区分。
 * <p>
 * 分页、过滤、排序都从这个容器里取值，get 的返回值语义（null 还是空串）直接决定下游是走默认值还是走空值分支。
 * </p>
 */
public class RequestParamMapTest {

    @Test
    public void getShouldReturnNullWhenAbsent() {
        assertNull(RequestParamMap.create().get("absent"));
    }

    @Test
    public void hasShouldDistinguishPresentAndAbsent() {
        RequestParamMap map = RequestParamMap.create().put("a", "1");

        assertTrue(map.has("a"));
        assertFalse(map.has("b"));
    }

    @Test
    public void putShouldConvertIntegerToString() {
        assertEquals("3", RequestParamMap.create().put("limit", 3).get("limit"));
    }

    @Test
    public void putShouldConvertBooleanToString() {
        assertEquals("true", RequestParamMap.create().put("flag", true).get("flag"));
    }

    @Test
    public void putShouldIgnoreEmptyString() {
        // 设计如此：空串视为「没传」，与缺失走同一分支，避免业务侧出现「有值但为空」的第三种状态
        RequestParamMap map = RequestParamMap.create().put("q", "");

        assertFalse(map.has("q"));
        assertNull(map.get("q"));
    }

    @Test
    public void mapShouldPreserveInsertionOrder() {
        RequestParamMap map = RequestParamMap.create().put("b", "2").put("a", "1");

        assertEquals("[b, a]", map.map().keySet().toString());
    }

    @Test
    public void mapShouldExposeAllEntries() {
        RequestParamMap map = RequestParamMap.create().put("a", "1").put("b", 2L);

        assertEquals(2, map.map().size());
        assertEquals("2", map.map().get("b"));
    }
}
