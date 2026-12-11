package com.bytehonor.sdk.framework.server.web.request;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import com.bytehonor.sdk.framework.lang.constant.PageLimits;
import com.bytehonor.sdk.framework.lang.query.QueryPager;

/**
 * 分页门面测试：验证缺省值、页码到偏移量的换算、以及每页条数的硬上限。
 * <p>
 * 这三个规则如果任一失效，表现是「一次查询把整张表拉回内存」或者「翻页结果与前端算的不一致」，
 * 都属于线上才会暴露的问题，所以在 SDK 侧锁死。
 * </p>
 */
public class RequestPagerTest {

    private MockHttpServletRequest request(String key, String value) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (key != null && value != null) {
            request.addParameter(key, value);
        }
        return request;
    }

    @Test
    public void pagerShouldUseDefaultsWhenNoParameter() {
        QueryPager pager = RequestPager.pager(new MockHttpServletRequest());

        assertEquals(PageLimits.LIMIT_DEF, pager.getLimit());
        assertEquals(PageLimits.OFFSET_DEF, pager.getOffset());
    }

    @Test
    public void pagerShouldComputeOffsetFromPageAndLimit() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addParameter("page", "3");
        request.addParameter("limit", "20");

        QueryPager pager = RequestPager.pager(request);

        assertEquals(20, pager.getLimit());
        assertEquals(40, pager.getOffset());
    }

    @Test
    public void pagerShouldKeepLargeLimitWhenNotUsingLimitFacade() {
        // pager() 不做截断，由调用方决定；截断只发生在 limit() 这一档
        MockHttpServletRequest request = request("limit", "5000");

        assertEquals(5000, RequestPager.pager(request).getLimit());
    }

    @Test
    public void limitShouldClampToMaxTop() {
        MockHttpServletRequest request = request("limit", "5000");

        assertEquals(PageLimits.LIMIT_MAX_TOP, RequestPager.limit(request));
    }

    @Test
    public void limitShouldPassThroughNormalValue() {
        assertEquals(50, RequestPager.limit(request("limit", "50")));
    }

    @Test
    public void pageShouldFallbackToOneWhenIllegal() {
        // 非法页码不能让 offset 变成负数
        assertEquals(PageLimits.PAGE_DEF, RequestPager.page(request("page", "abc")));
    }

    @Test
    public void pageShouldPassThroughNormalValue() {
        assertEquals(7, RequestPager.page(request("page", "7")));
    }

    @Test
    public void pagerMapShouldBehaveLikeRequest() {
        RequestParamMap map = RequestParamMap.create().put("page", 2).put("limit", 10);

        QueryPager pager = RequestPager.pager(map);

        assertEquals(10, pager.getLimit());
        assertEquals(10, pager.getOffset());
    }
}
