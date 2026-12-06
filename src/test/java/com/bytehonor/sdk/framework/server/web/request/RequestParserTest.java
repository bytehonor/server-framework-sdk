package com.bytehonor.sdk.framework.server.web.request;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.bytehonor.sdk.framework.lang.constant.QueryLogic;
import com.bytehonor.sdk.framework.lang.core.map.KeyValueMap;
import com.bytehonor.sdk.framework.lang.query.QueryCondition;

public class RequestParserTest {

    @Test
    public void test1() {

        KeyValueMap map = new KeyValueMap();
        map.put("create_at", 123L);

        QueryCondition condition = RequestParser.condition(Student.class, QueryLogic.AND, map);
        
        assertTrue(condition.has(Student::getCreateAt), "*test1*");
    }
    
    @Test
    public void test2() {

        KeyValueMap map = new KeyValueMap();
        map.put("createAt", 123L);

        QueryCondition condition = RequestParser.condition(Student.class, QueryLogic.AND, map);
        
        assertTrue(condition.has(Student::getCreateAt), "*test2*");
    }

}
