package com.bytehonor.sdk.framework.server.web.request;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.bytehonor.sdk.framework.lang.query.QueryCondition;

public class RequestParserTest {

    @Test
    public void test1() {

        KeyValueMap map = new KeyValueMap();
        map.put("create_at", 123L);

        QueryCondition condition = RequestParser.condition(Student.class, map);

        assertTrue(condition.has(Student::getCreateAt), "*test1*");
    }

    @Test
    public void test2() {

        KeyValueMap map = new KeyValueMap();
        map.put("createAt", 123L);

        QueryCondition condition = RequestParser.condition(Student.class, map);

        assertTrue(condition.has(Student::getCreateAt), "*test2*");
    }

    /**
     * 拼错的操作符必须报错，不能静默降级为等值查询。
     */
    @Test
    public void unsupportedOperatorShouldThrow() {

        KeyValueMap map = new KeyValueMap();
        map.put("createAt__eqt", 123L);

        assertThrows(IllegalArgumentException.class, () -> RequestParser.condition(Student.class, map));
    }

    /**
     * 操作符大小写不敏感。
     */
    @Test
    public void upperCaseOperatorShouldWork() {

        KeyValueMap map = new KeyValueMap();
        map.put("nickname__LIKE", "boy");

        QueryCondition condition = RequestParser.condition(Student.class, map);

        assertTrue(condition.has(Student::getNickname), "*upperCaseOperator*");
    }

    /**
     * 值按字段声明类型落地：字符串 "18" 应转成 Integer。
     */
    @Test
    public void valueShouldBeParsedByFieldType() {

        KeyValueMap map = new KeyValueMap();
        map.put("age__egt", "18");

        QueryCondition condition = RequestParser.condition(Student.class, map);

        Object value = condition.getFilterSet().getFilters().get(0).getValue();
        assertTrue(value instanceof Integer, "*valueShouldBeParsedByFieldType*");
    }
}
