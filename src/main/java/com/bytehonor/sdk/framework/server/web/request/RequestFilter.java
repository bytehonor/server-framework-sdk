package com.bytehonor.sdk.framework.server.web.request;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.bean.meta.MetaField;
import com.bytehonor.sdk.framework.lang.bean.meta.MetaModel;
import com.bytehonor.sdk.framework.lang.constant.HttpConstants;
import com.bytehonor.sdk.framework.lang.constant.ValueKind;
import com.bytehonor.sdk.framework.lang.constant.ValueOperator;
import com.bytehonor.sdk.framework.lang.core.StringKit;
import com.bytehonor.sdk.framework.lang.query.QueryFilter;
import com.bytehonor.sdk.framework.lang.text.TextSplitter;

/**
 * 过滤条件装配：把「参数名 + 参数值」转成 {@link QueryFilter} 列表。
 * <p>
 * 三条硬规则：
 * </p>
 * <ol>
 * <li><b>列名白名单</b>：不在实体字段内的参数直接丢弃，不进入条件；分页、排序等控制参数由
 * {@link #IGNORES} 排除；</li>
 * <li><b>类型在解析处落地</b>：值按字段声明类型转成真值（{@link ValueKind#parse(String)}），
 * 转换失败即抛 {@link IllegalArgumentException}，不把错误推迟到 SQL 绑定；</li>
 * <li><b>操作符必须合法</b>：无法识别的操作符直接抛错，不静默降级为等值查询。</li>
 * </ol>
 *
 * @author lijianqiang
 */
public final class RequestFilter {

    private static final Logger LOG = LoggerFactory.getLogger(RequestFilter.class);

    /**
     * 控制参数白名单：不属于业务字段，装配过滤时跳过。
     */
    private static final Set<String> IGNORES = Set.of(HttpConstants.COUNT_KEY, HttpConstants.LIMIT_KEY,
            HttpConstants.OFFSET_KEY, HttpConstants.PAGE_KEY, HttpConstants.SORT_KEY, HttpConstants.TOKEN_KEY);

    private RequestFilter() {
    }

    /**
     * @param model 实体元数据，用于列名白名单与类型判断
     * @param map 请求参数
     * @return 过滤项列表，无有效条件时返回空列表
     */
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

    /**
     * @param model 实体元数据
     * @param raw 原始参数名，形如 {@code age__egt}
     * @param value 原始参数值
     * @return 过滤项，无有效条件时返回空对象
     */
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

        MetaField field = model.getIfPresent(fieldName);
        if (field == null) {
            LOG.debug("filter field null, fieldName:{}, raw:{}", fieldName, raw);
            return null;
        }

        ValueOperator operator = ValueOperator.codeOf(opt);
        if (operator == null) {
            throw new IllegalArgumentException("unsupported operator: " + opt + ", param: " + raw);
        }
        if (operator == ValueOperator.ASC || operator == ValueOperator.DESC || operator == ValueOperator.BETWEEN) {
            throw new IllegalArgumentException("unsupported filter operator: " + opt + ", param: " + raw);
        }

        ValueKind kind = field.getKind();
        String column = field.getColumn();

        LOG.debug("filter column:{}, opt:{}, kind:{}, raw:{}", column, opt, kind.code(), raw);
        if (ValueOperator.IN.equals(operator)) {
            return QueryFilter.in(column, TextSplitter.split(value), kind);
        }
        return QueryFilter.of(column, kind.parse(value), kind, operator);
    }
}
