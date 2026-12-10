package com.bytehonor.sdk.framework.server.web.request;

import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.bean.meta.MetaField;
import com.bytehonor.sdk.framework.lang.bean.meta.MetaModel;
import com.bytehonor.sdk.framework.lang.bean.meta.MetaParser;
import com.bytehonor.sdk.framework.lang.constant.HttpConstants;
import com.bytehonor.sdk.framework.lang.constant.ValueKind;
import com.bytehonor.sdk.framework.lang.constant.ValueOperator;
import com.bytehonor.sdk.framework.lang.core.BooleanKit;
import com.bytehonor.sdk.framework.lang.core.IntegerKit;
import com.bytehonor.sdk.framework.lang.core.LongKit;
import com.bytehonor.sdk.framework.lang.core.StringKit;
import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.lang.query.QueryCondition;
import com.bytehonor.sdk.framework.lang.query.QueryFilter;
import com.bytehonor.sdk.framework.lang.query.QueryOrder;
import com.bytehonor.sdk.framework.lang.query.QueryPager;
import com.bytehonor.sdk.framework.lang.text.TextSpliter;

import jakarta.servlet.http.HttpServletRequest;

/**
 * HTTP 查询参数解析器：把请求参数装配成 {@link QueryCondition}。
 * <p>
 * 参数名即列名，{@code 列名__操作符} 表示过滤条件（不带后缀等价于 {@code eq}），{@code sort} 表示排序。
 * 解析遵循三条硬规则：
 * </p>
 * <ol>
 * <li><b>列名白名单</b>：不在实体字段内的参数直接丢弃，不进入条件；</li>
 * <li><b>类型在解析处落地</b>：值按字段声明类型转成真值（{@link ValueKind#parse(String)}），
 * 转换失败即抛 {@link IllegalArgumentException}，不把错误推迟到 SQL 绑定；</li>
 * <li><b>操作符必须合法</b>：无法识别的操作符直接抛错，不静默降级为等值查询。</li>
 * </ol>
 *
 * @author lijianqiang
 */
public final class RequestParser {

    private static final Logger LOG = LoggerFactory.getLogger(RequestParser.class);

    private static final Set<String> IGNORES = Set.of(HttpConstants.COUNT_KEY, HttpConstants.LIMIT_KEY,
            HttpConstants.OFFSET_KEY, HttpConstants.PAGE_KEY, HttpConstants.SORT_KEY, "token");

    private RequestParser() {
    }

    public static QueryCondition and(HttpServletRequest request) {
        RequestParamMap map = map(request);
        return QueryCondition.create(pager(map));
    }

    public static QueryCondition and(Class<?> clazz, HttpServletRequest request) {
        RequestParamMap map = map(request);
        return condition(clazz, map);
    }

    public static QueryCondition condition(Class<?> clazz, RequestParamMap map) {
        Tools.requireNonNull(clazz, "clazz");
        Tools.requireNonNull(map, "map");

        MetaModel model = MetaParser.parse(clazz);

        QueryCondition condition = QueryCondition.create(pager(map));
        condition.filters(filters(model, map.map()));
        condition.orders(orders(model, map.get(HttpConstants.SORT_KEY)));
        return condition;
    }

    public static QueryPager pager(HttpServletRequest request) {
        RequestParamMap map = map(request);
        return pager(map);
    }

    /**
     * 解析分页参数。
     * <p>
     * <b>两个默认值必须显式记住</b>：本方法默认 {@code countRequired = true}（Web 列表通常要总数），
     * 仅在「已翻页且请求带 count 参数」时才读请求值；而 {@link QueryPager} 自身默认 {@code false}。
     * 因此 {@code RequestParser.and(...)} 与 {@code QueryCondition.and()} 造出的条件默认相反。
     * </p>
     * <p>
     * page 与 offset 同时存在时，offset 覆盖 page。
     * </p>
     *
     * @param map 请求参数
     * @return 分页参数
     */
    public static QueryPager pager(RequestParamMap map) {
        Tools.requireNonNull(map, "map");

        int limit = HttpConstants.LIMIT_DEF;
        if (map.has(HttpConstants.LIMIT_KEY)) {
            limit = IntegerKit.optional(map.get(HttpConstants.LIMIT_KEY), HttpConstants.LIMIT_DEF);
        }

        int offset = HttpConstants.OFFSET_DEF;
        if (map.has(HttpConstants.PAGE_KEY)) {
            int page = IntegerKit.optional(map.get(HttpConstants.PAGE_KEY), HttpConstants.PAGE_DEF);
            offset = (page - 1) * limit;
        }
        if (map.has(HttpConstants.OFFSET_KEY)) {
            offset = IntegerKit.optional(map.get(HttpConstants.OFFSET_KEY), HttpConstants.OFFSET_DEF);
        }

        boolean countRequired = true;
        if (offset > 0 && map.has(HttpConstants.COUNT_KEY)) {
            countRequired = BooleanKit.optional(map.get(HttpConstants.COUNT_KEY), false);
        }
        return QueryPager.of(countRequired, offset, limit);
    }

    public static List<QueryFilter> filters(MetaModel model, Map<String, String> map) {
        if (map.isEmpty()) {
            return new ArrayList<QueryFilter>();
        }
        List<QueryFilter> filters = new ArrayList<QueryFilter>(map.size() * 2);
        for (Entry<String, String> entry : map.entrySet()) {
            if (IGNORES.contains(entry.getKey())) {
                continue;
            }
            QueryFilter filter = filterNullable(model, entry.getKey(), entry.getValue());
            if (filter != null) {
                filters.add(filter);
            }
        }
        return filters;
    }

    public static QueryFilter filter(MetaModel model, String raw, String value) {
        QueryFilter filter = filterNullable(model, raw, value);
        if (filter == null) {
            return QueryFilter.non();
        }
        return filter;
    }

    private static QueryFilter filterNullable(MetaModel model, String raw, String value) {
        if (StringKit.isEmpty(raw) || StringKit.isEmpty(value)) {
            return null; // value 为空字符则丢弃
        }

        RequestFieldPair pair = RequestFieldPair.parse(raw);
        String fieldName = pair.getField();
        String opt = pair.getOpt();

        ValueOperator operator = ValueOperator.keyOf(opt);
        if (operator == null) {
            throw new IllegalArgumentException("unsupported operator: " + opt + ", param: " + raw);
        }

        MetaField field = model.getIfPresent(fieldName);
        if (field == null) {
            LOG.debug("filter field null, fieldName:{}, raw:{}", fieldName, raw);
            return null;
        }

        ValueKind kind = ValueKind.ofName(field.getType());
        String column = field.getColumn();

        LOG.debug("filter column:{}, opt:{}, kind:{}, raw:{}", column, opt, kind.key(), raw);
        if (ValueOperator.IN.equals(operator)) {
            return QueryFilter.in(column, TextSpliter.split(value), kind);
        }
        return QueryFilter.of(column, kind.parse(value), kind, operator);
    }

    public static List<QueryOrder> orders(MetaModel model, String value) {
        List<QueryOrder> orders = new ArrayList<QueryOrder>();
        if (StringKit.isEmpty(value)) {
            return orders;
        }

        List<String> list = TextSpliter.split(value);
        for (String src : list) {
            QueryOrder order = orderNullable(model, src);
            if (order != null) {
                orders.add(order);
            }
        }
        return orders;
    }

    public static QueryOrder order(MetaModel model, String value) {
        QueryOrder order = orderNullable(model, value);
        if (order == null) {
            return QueryOrder.asc("");
        }
        return order;
    }

    private static QueryOrder orderNullable(MetaModel model, String value) {
        RequestFieldPair pair = RequestFieldPair.parse(value);
        String fieldName = pair.getField();
        String opt = pair.getOpt();
        if (StringKit.isEmpty(fieldName) || StringKit.isEmpty(opt)) {
            LOG.warn("doMakeOrder failed, value:{}", value);
            return null;
        }

        if (model.contains(fieldName) == false) {
            LOG.warn("doMakeOrder not field, value:{}", value);
            return null;
        }

        LOG.debug("doMakeOrder fieldName:{}, opt:{}, value:{}", fieldName, opt, value);
        if (HttpConstants.SORT_DESC.equals(opt)) {
            return QueryOrder.desc(fieldName);
        }

        if (HttpConstants.SORT_ASC.equals(opt)) {
            return QueryOrder.asc(fieldName);
        }
        return null;
    }
    
    /**
     * @param request
     * @return
     */
    public static RequestParamMap map(HttpServletRequest request) {
        Tools.requireNonNull(request, "request");
        RequestParamMap map = new RequestParamMap();

        Enumeration<String> names = request.getParameterNames();
        while (names.hasMoreElements()) {
            String key = names.nextElement();
            map.put(key, request.getParameter(key));
        }

        return map;
    }

    /**
     * @param request
     * @return
     */
    public static boolean counted(HttpServletRequest request) {
        return BooleanKit.optional(optional(request, HttpConstants.COUNT_KEY), false);
    }

    /**
     * @param request
     * @return
     */
    public static int limit(HttpServletRequest request) {
        int res = IntegerKit.optional(optional(request, HttpConstants.LIMIT_KEY), HttpConstants.LIMIT_DEF);
        if (res > HttpConstants.LIMIT_MAX_TOP) {
            res = HttpConstants.LIMIT_MAX_TOP;
        }
        return res;
    }

    /**
     * @param request
     * @return
     */
    public static int offset(HttpServletRequest request) {
        return IntegerKit.optional(optional(request, HttpConstants.OFFSET_KEY), HttpConstants.OFFSET_DEF);
    }

    /**
     * @param request
     * @return
     */
    public static int page(HttpServletRequest request) {
        return IntegerKit.optional(optional(request, HttpConstants.PAGE_KEY), HttpConstants.PAGE_DEF);
    }

    /**
     * @param request
     * @param key
     * @return
     */
    public static Integer integerOptional(HttpServletRequest request, String key) {
        return integerOptional(request, key, null);
    }

    /**
     * @param request
     * @param key
     * @param def
     * @return
     */
    public static Integer integerOptional(HttpServletRequest request, String key, Integer def) {
        return IntegerKit.optional(optional(request, key), def);
    }

    /**
     * @param request
     * @param key
     * @return
     */
    public static Integer integerRequired(HttpServletRequest request, String key) {
        Integer val = integerOptional(request, key);
        Tools.requireNonNull(val, key);
        return val;
    }

    /**
     * @param request
     * @param key
     * @param def
     * @return
     */
    public static Long longOptional(HttpServletRequest request, String key, Long def) {
        return LongKit.optional(optional(request, key), def);
    }

    /**
     * @param request
     * @param key
     * @return
     */
    public static Long longOptional(HttpServletRequest request, String key) {
        return longOptional(request, key, null);
    }

    /**
     * @param request
     * @param key
     * @return
     */
    public static Long longRequired(HttpServletRequest request, String key) {
        Long val = longOptional(request, key, null);
        Tools.requireNonNull(val, key);
        return val;
    }

    /**
     * @param request
     * @param key
     * @param def
     * @return
     */
    public static Boolean booleanOptional(HttpServletRequest request, String key, Boolean def) {
        return BooleanKit.optional(optional(request, key), def);
    }

    /**
     * @param request
     * @param key
     * @return
     */
    public static Boolean booleanOptional(HttpServletRequest request, String key) {
        return booleanOptional(request, key, null);
    }

    /**
     * @param request
     * @param key
     * @return
     */
    public static Boolean booleanRequired(HttpServletRequest request, String key) {
        Boolean val = booleanOptional(request, key, null);
        Tools.requireNonNull(val, key);
        return val;
    }

    /**
     * @param request
     * @param key
     * @param def
     * @return
     */
    public static String optional(HttpServletRequest request, String key, String def) {
        String val = optional(request, key);
        return val != null ? val : def;
    }

    /**
     * @param request
     * @param key
     * @return
     */
    public static String optional(HttpServletRequest request, String key) {
        Tools.requireNonNull(request, "request");
        Tools.requireNonNull(key, "key");
        return request.getParameter(key);
    }

    /**
     * @param request
     * @param key
     * @return
     */
    public static String required(HttpServletRequest request, String key) {
        String val = optional(request, key);
        Tools.requireNonNull(val, key);
        return val;
    }
}
