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
     * 只取每页条数，并按 {@link PageLimits#LIMIT_MAX_TOP} 截断。
     * <p>
     * 与 {@link #pager(jakarta.servlet.http.HttpServletRequest)} 的区别：本方法对上限做截断，
     * 用于「批量拉取时防止一次拉太多」的场景；{@code pager()} 不做截断，由调用方自行决定。
     * </p>
     *
     * @param request 请求
     * @return 每页条数，不超过硬上限
     */
    public static int limit(HttpServletRequest request) {
        int limit = pager(request).getLimit();
        return limit > PageLimits.LIMIT_MAX_TOP ? PageLimits.LIMIT_MAX_TOP : limit;
    }

    /**
     * 只取页码，缺省为 {@link PageLimits#PAGE_DEF}。
     *
     * @param request 请求
     * @return 页码，从 1 开始
     */
    public static int page(HttpServletRequest request) {
        int page = IntegerKit.optional(RequestGetter.optional(request, HttpConstants.PAGE_KEY), PageLimits.PAGE_DEF);
        return page > 0 ? page : PageLimits.PAGE_DEF;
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
