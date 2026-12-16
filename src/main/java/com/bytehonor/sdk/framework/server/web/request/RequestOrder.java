package com.bytehonor.sdk.framework.server.web.request;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.bean.meta.MetaField;
import com.bytehonor.sdk.framework.lang.bean.meta.MetaModel;
import com.bytehonor.sdk.framework.lang.constant.HttpConstants;
import com.bytehonor.sdk.framework.lang.core.StringKit;
import com.bytehonor.sdk.framework.lang.query.QueryOrder;
import com.bytehonor.sdk.framework.lang.text.TextSplitter;

/**
 * 排序条件装配：把 {@code sort} 参数转成 {@link QueryOrder} 列表。
 * <p>
 * 参数形如 {@code sort=createAt__desc,age__asc}，逗号分隔多个排序项；列名不在实体字段内的项直接丢弃，
 * 排序方向只认 {@code asc} / {@code desc}。
 * </p>
 *
 * @author lijianqiang
 */
public final class RequestOrder {

    private static final Logger LOG = LoggerFactory.getLogger(RequestOrder.class);

    private RequestOrder() {
    }

    /**
     * @param model 实体元数据，用于列名白名单
     * @param value 原始排序参数
     * @return 排序项列表，无有效项时返回空列表
     */
    public static List<QueryOrder> orders(MetaModel model, String value) {
        List<QueryOrder> orders = new ArrayList<QueryOrder>();
        if (StringKit.isEmpty(value)) {
            return orders;
        }

        List<String> list = TextSplitter.split(value);
        for (String src : list) {
            QueryOrder order = orderNullable(model, src);
            if (order != null) {
                orders.add(order);
            }
        }
        return orders;
    }

    /**
     * @param model 实体元数据
     * @param value 单个排序项，形如 {@code createAt__desc}
     * @return 排序项，无有效项时返回空对象
     */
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

        MetaField field = model.getIfPresent(fieldName);
        if (field == null) {
            LOG.warn("doMakeOrder not field, value:{}", value);
            return null;
        }

        String column = field.getColumn();
        LOG.debug("doMakeOrder column:{}, opt:{}, value:{}", column, opt, value);
        if (HttpConstants.SORT_DESC.equals(opt)) {
            return QueryOrder.desc(column);
        }

        if (HttpConstants.SORT_ASC.equals(opt)) {
            return QueryOrder.asc(column);
        }
        return null;
    }
}
