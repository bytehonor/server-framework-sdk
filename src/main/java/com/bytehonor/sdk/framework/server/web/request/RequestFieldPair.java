package com.bytehonor.sdk.framework.server.web.request;

import com.bytehonor.sdk.framework.lang.constant.ValueOperator;
import com.bytehonor.sdk.framework.lang.core.StringKit;

/**
 * 查询参数中的“字段+操作符”组合模型。
 * 
 * @author lijianqiang
 */
public class RequestFieldPair {

    /**
     * 字段与操作符的分隔符。
     */
    public static final String SPL = "__";

    /**
     * 默认操作符：等于。
     */
    public static final String EQ = ValueOperator.EQ.code();

    private String field;

    private String opt;

    public RequestFieldPair() {
        this.field = "";
        this.opt = EQ;
    }

    /**
     * 组装字段与操作符字符串。
     * 
     * @param field 字段名
     * @param opt 操作符
     * @return key__opt 格式字符串
     */
    public static String make(String field, String opt) {
        return new StringBuilder().append(field).append(SPL).append(opt).toString();
    }

    /**
     * 解析字段与操作符组合字符串。
     * <p>
     * 分隔符位置允许为 1，因此单字符列名（如 {@code x__eq}）也能正确拆出操作符；
     * 早期实现要求位置大于 1，会把整串当作列名，导致该条件静默失效。
     * </p>
     *
     * @param raw 原始字符串
     * @return 解析后的对象，空值时返回默认对象
     */
    public static RequestFieldPair parse(String raw) {
        RequestFieldPair model = new RequestFieldPair();
        if (StringKit.isEmpty(raw)) {
            return model;
        }
        int diff = 2;
        int at = raw.indexOf(SPL);
        if (at > 0) {
            int length = raw.length();
            model.setField(raw.substring(0, at));
            model.setOpt(raw.substring(at + diff, length));
        } else {
            model.setField(raw);
        }
        return model;
    }

    public String getField() {
        return field;
    }

    public void setField(String field) {
        this.field = field;
    }

    public String getOpt() {
        return opt;
    }

    public void setOpt(String opt) {
        this.opt = opt;
    }

}
