package com.bytehonor.sdk.framework.server.web.request;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.bytehonor.sdk.framework.lang.bean.meta.MetaModel;
import com.bytehonor.sdk.framework.lang.bean.meta.MetaParser;
import com.bytehonor.sdk.framework.lang.query.QueryFilter;

public class RequestFilterTest {

    private static final MetaModel MODEL = MetaParser.parse(Student.class);

    private static Map<String, String> params(String key, String value) {
        Map<String, String> map = new LinkedHashMap<String, String>();
        map.put(key, value);
        return map;
    }

    /**
     * 下划线列名可直接命中。
     */
    @Test
    public void columnNameShouldMatch() {
        List<QueryFilter> filters = RequestFilter.filters(MODEL, params("create_at", "123"));

        assertEquals(1, filters.size());
        assertEquals("create_at", filters.get(0).getColumn());
    }

    /**
     * 驼峰字段名也应命中，并规范化成列名。
     */
    @Test
    public void camelNameShouldMatch() {
        List<QueryFilter> filters = RequestFilter.filters(MODEL, params("createAt", "123"));

        assertEquals(1, filters.size());
        assertEquals("create_at", filters.get(0).getColumn());
    }

    /**
     * 拼错的操作符必须报错，不能静默降级为等值查询。
     */
    @Test
    public void unsupportedOperatorShouldThrow() {
        assertThrows(IllegalArgumentException.class,
                () -> RequestFilter.filters(MODEL, params("createAt__eqt", "123")));
    }

    /**
     * 操作符大小写不敏感。
     */
    @Test
    public void upperCaseOperatorShouldWork() {
        List<QueryFilter> filters = RequestFilter.filters(MODEL, params("nickname__LIKE", "boy"));

        assertEquals(1, filters.size());
        assertEquals("nickname", filters.get(0).getColumn());
    }

    /**
     * 值按字段声明类型落地：字符串 "18" 应转成 Integer。
     */
    @Test
    public void valueShouldBeParsedByFieldType() {
        List<QueryFilter> filters = RequestFilter.filters(MODEL, params("age__egt", "18"));

        assertTrue(filters.get(0).getValue() instanceof Integer);
    }

    /**
     * 不在实体字段内的参数直接丢弃。
     */
    @Test
    public void unknownFieldShouldBeDropped() {
        assertTrue(RequestFilter.filters(MODEL, params("nope", "1")).isEmpty());
    }

    /**
     * 未知字段即使带未知操作符，也应作为无关参数丢弃，而不是因操作符校验先报错。
     */
    @Test
    public void unknownFieldWithUnknownOperatorShouldBeDropped() {
        assertTrue(RequestFilter.filters(MODEL, params("utm__source", "x")).isEmpty());
    }

    /**
     * 排序操作符不属于过滤操作符。
     */
    @Test
    public void sortOperatorsShouldBeRejectedInFilter() {
        assertThrows(IllegalArgumentException.class,
                () -> RequestFilter.filters(MODEL, params("createAt__desc", "1")));
        assertThrows(IllegalArgumentException.class,
                () -> RequestFilter.filters(MODEL, params("createAt__asc", "1")));
    }

    /**
     * BETWEEN 当前没有对应的 JDBC 条件构造，不能在过滤参数里被静默接受。
     */
    @Test
    public void betweenOperatorShouldBeRejectedInFilter() {
        assertThrows(IllegalArgumentException.class,
                () -> RequestFilter.filters(MODEL, params("createAt__between", "1,2")));
    }

    /**
     * 分页、排序等控制参数不进入过滤条件。
     */
    @Test
    public void controlParamShouldBeIgnored() {
        Map<String, String> map = new LinkedHashMap<String, String>();
        map.put("limit", "10");
        map.put("sort", "createAt__desc");
        map.put("count", "true");

        assertTrue(RequestFilter.filters(MODEL, map).isEmpty());
    }
}
