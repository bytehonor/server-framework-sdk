package com.bytehonor.sdk.framework.server.web.request;

import com.bytehonor.sdk.framework.lang.bean.meta.MetaModel;
import com.bytehonor.sdk.framework.lang.bean.meta.MetaParser;
import com.bytehonor.sdk.framework.lang.constant.HttpConstants;
import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.lang.query.QueryCondition;

import jakarta.servlet.http.HttpServletRequest;

/**
 * 查询条件门面：把请求参数装配成 {@link QueryCondition}。
 * <p>
 * 本类只做编排，具体职责已拆开——改其中某一环不需要动这里：
 * </p>
 * <ul>
 * <li>{@link RequestGetter}：HTTP 参数取值；</li>
 * <li>{@link RequestPager}：分页解析；</li>
 * <li>{@link RequestFilters}：过滤装配（列名白名单、类型落地、操作符合法性）；</li>
 * <li>{@link RequestSorts}：排序解析。</li>
 * </ul>
 * <p>
 * 装配规则：分页、过滤、排序全部基于同一个 {@link RequestParamMap}，不会二次读取 request。
 * </p>
 *
 * @author lijianqiang
 */
public final class RequestParser {

    private RequestParser() {
    }

    /**
     * 只解析分页，不装配过滤与排序。
     *
     * @param request 请求
     * @return 条件（分页已设置，过滤与排序为空）
     */
    public static QueryCondition and(HttpServletRequest request) {
        return QueryCondition.create(RequestPager.pager(request));
    }

    /**
     * 按实体元数据解析分页、过滤与排序。
     *
     * @param clazz 实体类型
     * @param request 请求
     * @return 条件
     */
    public static QueryCondition and(Class<?> clazz, HttpServletRequest request) {
        return condition(clazz, RequestGetter.map(request));
    }

    /**
     * 按实体元数据解析分页、过滤与排序。
     *
     * @param clazz 实体类型
     * @param map 请求参数
     * @return 条件
     */
    public static QueryCondition condition(Class<?> clazz, RequestParamMap map) {
        Tools.requireNonNull(clazz, "clazz");
        Tools.requireNonNull(map, "map");

        MetaModel model = MetaParser.parse(clazz);

        QueryCondition condition = QueryCondition.create(RequestPager.pager(map));
        condition.filters(RequestFilters.filters(model, map.map()));
        condition.orders(RequestSorts.orders(model, map.get(HttpConstants.SORT_KEY)));
        return condition;
    }
}
