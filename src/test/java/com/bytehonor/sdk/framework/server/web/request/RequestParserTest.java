package com.bytehonor.sdk.framework.server.web.request;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.bytehonor.sdk.framework.lang.query.QueryCondition;

/**
 * 门面测试：只验证「分页、过滤、排序三件事被串起来」，细项规则见
 * {@link RequestFiltersTest} 与 {@link RequestSortsTest}。
 */
public class RequestParserTest {

    @Test
    public void conditionShouldAssemblePagerFiltersAndOrders() {
        RequestParamMap map = new RequestParamMap();
        map.put("age__egt", "18");
        map.put("sort", "createAt__desc");
        map.put("limit", "5");
        map.put("offset", "10");

        QueryCondition condition = RequestParser.condition(Student.class, map);

        assertTrue(condition.filtered(), "*filters*");
        assertTrue(condition.ordered(), "*orders*");
        assertEquals(5, condition.limit());
        assertEquals(10, condition.offset());
    }

    @Test
    public void conditionShouldBeEmptyWithoutParams() {
        QueryCondition condition = RequestParser.condition(Student.class, new RequestParamMap());

        assertFalse(condition.filtered());
        assertFalse(condition.ordered());
    }
}
