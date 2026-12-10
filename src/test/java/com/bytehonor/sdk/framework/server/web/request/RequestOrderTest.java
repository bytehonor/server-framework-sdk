package com.bytehonor.sdk.framework.server.web.request;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.bytehonor.sdk.framework.lang.bean.meta.MetaModel;
import com.bytehonor.sdk.framework.lang.bean.meta.MetaParser;
import com.bytehonor.sdk.framework.lang.query.QueryOrder;

public class RequestOrderTest {

    private static final MetaModel MODEL = MetaParser.parse(Student.class);

    /**
     * 逗号分隔多个排序项，方向只认 asc / desc。
     */
    @Test
    public void ordersShouldParseMultiple() {
        List<QueryOrder> orders = RequestOrder.orders(MODEL, "createAt__desc,age__asc");

        assertEquals(2, orders.size());

        assertEquals("create_at", orders.get(0).getColumn());
        assertEquals("DESC", orders.get(0).getSorter());

        assertEquals("age", orders.get(1).getColumn());
        assertEquals("ASC", orders.get(1).getSorter());
    }

    /**
     * 不在实体字段内的排序项直接丢弃，不影响其它项。
     */
    @Test
    public void unknownFieldShouldBeDropped() {
        List<QueryOrder> orders = RequestOrder.orders(MODEL, "nope__desc,age__asc");

        assertEquals(1, orders.size());
        assertEquals("age", orders.get(0).getColumn());
    }

    /**
     * 无法识别的方向丢弃，不默认成 asc。
     */
    @Test
    public void unknownDirectionShouldBeDropped() {
        assertTrue(RequestOrder.orders(MODEL, "createAt__sideways").isEmpty());
    }

    /**
     * 空参数返回空列表。
     */
    @Test
    public void emptyShouldReturnEmpty() {
        assertTrue(RequestOrder.orders(MODEL, "").isEmpty());
    }
}
