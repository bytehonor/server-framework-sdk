package com.bytehonor.sdk.framework.server.web.request;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.bytehonor.sdk.framework.lang.query.QueryCondition;

public class RequestParserTest {

    @Test
    public void test1() {

        RequestParamMap map = new RequestParamMap();
        map.put("create_at", 123L);

        QueryCondition condition = RequestParser.condition(Student.class, map);

        assertTrue(condition.has(Student::getCreateAt), "*test1*");
    }

    @Test
    public void test2() {

        RequestParamMap map = new RequestParamMap();
        map.put("createAt", 123L);

        QueryCondition condition = RequestParser.condition(Student.class, map);

        assertTrue(condition.has(Student::getCreateAt), "*test2*");
    }

    /**
     * 拼错的操作符必须报错，不能静默降级为等值查询。
     */
    @Test
    public void unsupportedOperatorShouldThrow() {

        RequestParamMap map = new RequestParamMap();
        map.put("createAt__eqt", 123L);

        assertThrows(IllegalArgumentException.class, () -> RequestParser.condition(Student.class, map));
    }

    /**
     * 操作符大小写不敏感。
     */
    @Test
    public void upperCaseOperatorShouldWork() {

        RequestParamMap map = new RequestParamMap();
        map.put("nickname__LIKE", "boy");

        QueryCondition condition = RequestParser.condition(Student.class, map);

        assertTrue(condition.has(Student::getNickname), "*upperCaseOperator*");
    }

    /**
     * 值按字段声明类型落地：字符串 "18" 应转成 Integer。
     */
    @Test
    public void valueShouldBeParsedByFieldType() {

        RequestParamMap map = new RequestParamMap();
        map.put("age__egt", "18");

        QueryCondition condition = RequestParser.condition(Student.class, map);

        Object value = condition.getFilterSet().getFilters().get(0).getValue();
        assertTrue(value instanceof Integer, "*valueShouldBeParsedByFieldType*");
    }
}
