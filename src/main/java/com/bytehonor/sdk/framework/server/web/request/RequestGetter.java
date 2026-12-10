package com.bytehonor.sdk.framework.server.web.request;

import java.util.ArrayList;
import java.util.List;

import com.bytehonor.sdk.framework.lang.core.StringKit;

/**
 * @author lijianqiang
 *
 */
public class RequestGetter {

    public static List<Long> longs(String src) {
        List<Long> list = new ArrayList<Long>();
        if (StringKit.isEmpty(src)) {
            return list;
        }
        String[] arr = src.split(",");
        for (String a : arr) {
            if (StringKit.isEmpty(a)) {
                continue;
            }
            String value = a.trim();
            if (StringKit.isEmpty(value)) {
                continue;
            }
            list.add(Long.valueOf(value));
        }
        return list;
    }

    public static List<Integer> integers(String src) {
        List<Integer> list = new ArrayList<Integer>();
        if (StringKit.isEmpty(src)) {
            return list;
        }
        String[] arr = src.split(",");
        for (String a : arr) {
            if (StringKit.isEmpty(a)) {
                continue;
            }
            String value = a.trim();
            if (StringKit.isEmpty(value)) {
                continue;
            }
            list.add(Integer.valueOf(value));
        }
        return list;
    }

    public static List<String> strings(String src) {
        List<String> list = new ArrayList<String>();
        if (StringKit.isEmpty(src)) {
            return list;
        }
        String[] arr = src.split(",");
        for (String a : arr) {
            if (StringKit.isEmpty(a)) {
                continue;
            }
            String value = a.trim();
            if (StringKit.isEmpty(value)) {
                continue;
            }
            list.add(value);
        }
        return list;
    }
    
}
