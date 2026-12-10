package com.bytehonor.sdk.framework.server.web.request;

import com.bytehonor.sdk.framework.lang.constant.HttpConstants;
import com.bytehonor.sdk.framework.lang.constant.PageLimits;
import com.bytehonor.sdk.framework.lang.core.BooleanKit;
import com.bytehonor.sdk.framework.lang.core.IntegerKit;
import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.lang.query.QueryPager;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 分页参数解析：把请求参数转成 {@link QueryPager}。
 * <p>
 * <b>两个默认值必须显式记住</b>：本类默认 {@code counted = true}（Web 列表通常要总数），
 * 仅在「已翻页且请求带 count 参数」时才读请求值；而 {@link QueryPager} 自身默认 {@code false}。
 * 因此 {@code RequestParser.and(...)} 与 {@code QueryCondition.and()} 造出的条件默认相反。
 * </p>
 * <p>
 * page 与 offset 同时存在时，offset 覆盖 page。本类不做条数上限裁剪，上限由 SQL 渲染层兜底；
 * 需要「不超过 {@link PageLimits#LIMIT_MAX_TOP}」的业务，自行调用 {@code Math.min}。
 * </p>
 *
 * @author lijianqiang
 */
public final class RequestPager {

    private RequestPager() {
    }

    /**
     * @param request 请求
     * @return 分页参数
     */
    public static QueryPager pager(HttpServletRequest request) {
        return pager(RequestGetter.map(request));
    }

    /**
     * @param map 请求参数
     * @return 分页参数
     */
    public static QueryPager pager(RequestParamMap map) {
        Tools.requireNonNull(map, "map");

        int limit = PageLimits.LIMIT_DEF;
        if (map.has(HttpConstants.LIMIT_KEY)) {
            limit = IntegerKit.optional(map.get(HttpConstants.LIMIT_KEY), PageLimits.LIMIT_DEF);
        }

        int offset = PageLimits.OFFSET_DEF;
        if (map.has(HttpConstants.PAGE_KEY)) {
            int page = IntegerKit.optional(map.get(HttpConstants.PAGE_KEY), PageLimits.PAGE_DEF);
            offset = (page - 1) * limit;
        }
        if (map.has(HttpConstants.OFFSET_KEY)) {
            offset = IntegerKit.optional(map.get(HttpConstants.OFFSET_KEY), PageLimits.OFFSET_DEF);
        }

        boolean counted = true;
        if (offset > 0 && map.has(HttpConstants.COUNT_KEY)) {
            counted = BooleanKit.optional(map.get(HttpConstants.COUNT_KEY), false);
        }
        return QueryPager.of(counted, offset, limit);
    }
}
