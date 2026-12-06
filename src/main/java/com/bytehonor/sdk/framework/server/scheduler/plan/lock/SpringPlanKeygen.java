package com.bytehonor.sdk.framework.server.scheduler.plan.lock;

import java.time.LocalDateTime;

import com.bytehonor.sdk.framework.lang.constant.DateConstants;
import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.lang.util.TimeKit;

/**
 * @author lijianqiang
 *
 */
public class SpringPlanKeygen {

    public static String make(String prefix, LocalDateTime ldt) {
        Tools.requireNonNull(prefix, "prefix");
        Tools.requireNonNull(ldt, "ldt");

        return new StringBuilder().append(prefix).append(":").append(time(ldt)).toString();
    }

    public static String make(String prefix, long time) {
        Tools.requireNonNull(prefix, "prefix");

        return make(prefix, TimeKit.fromTimestamp(time));
    }

    private static String time(LocalDateTime ldt) {
        return ldt.format(DateConstants.YYYY_MM_DD_HH_MM);
    }
}
