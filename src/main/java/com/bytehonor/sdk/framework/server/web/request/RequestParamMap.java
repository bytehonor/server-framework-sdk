package com.bytehonor.sdk.framework.server.web.request;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import com.bytehonor.sdk.framework.lang.core.StringKit;

/**
 * 链式构建 {@code Map<String, String>}：将各类值转为字符串后放入，空字符串与 null 数值会被跳过。
 *
 * @author lijianqiang
 */
public class RequestParamMap {

    private final Map<String, String> map;

    public RequestParamMap() {
        this.map = new LinkedHashMap<String, String>();
    }

    public static RequestParamMap create() {
        return new RequestParamMap();
    }

    public RequestParamMap put(String key, Integer value) {
        Objects.requireNonNull(key, "key");
        if (value != null) {
            this.map.put(key, value.toString());
        }
        return this;
    }

    public RequestParamMap put(String key, Long value) {
        Objects.requireNonNull(key, "key");
        if (value != null) {
            this.map.put(key, value.toString());
        }
        return this;
    }

    public RequestParamMap put(String key, Boolean value) {
        Objects.requireNonNull(key, "key");
        if (value != null) {
            this.map.put(key, value.toString());
        }
        return this;
    }

    public RequestParamMap put(String key, Double value) {
        Objects.requireNonNull(key, "key");
        if (value != null) {
            this.map.put(key, value.toString());
        }
        return this;
    }

    public RequestParamMap put(String key, String value) {
        Objects.requireNonNull(key, "key");
        if (StringKit.isEmpty(value) == false) {
            this.map.put(key, value);
        }
        return this;
    }

    public String get(String key) {
        Objects.requireNonNull(key, "key");
        return map.get(key);
    }

    public boolean has(String key) {
        Objects.requireNonNull(key, "key");
        return map.containsKey(key);
    }

    public Map<String, String> map() {
        return map;
    }

}
