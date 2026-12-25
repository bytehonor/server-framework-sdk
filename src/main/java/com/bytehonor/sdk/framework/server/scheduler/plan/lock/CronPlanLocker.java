package com.bytehonor.sdk.framework.server.scheduler.plan.lock;

import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.core.StringKit;
import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.server.context.ServerContext;

/**
 * @author lijianqiang
 *
 */
public abstract class CronPlanLocker {

    private static final Logger LOG = LoggerFactory.getLogger(CronPlanLocker.class);

    private static final String CLAZZ = CronPlanLocker.class.getSimpleName();

    private final String name;

    public CronPlanLocker() {
        this.name = name();
    }

    public final boolean accept(LocalDateTime ldt) {
        Tools.requireNonNull(ldt, "ldt");

        String key = CronPlanLockKeys.make(name, ldt);
        if (lock(key) == false) {
            return false;
        }
        LOG.info("accept:{}", key);
        return true;
    }

    private String name() {
        String name = ServerContext.self().getName();
        if (StringKit.isEmpty(name) == false) {
            return name;
        }

        name = getClass().getSimpleName();
        if (StringKit.isEmpty(name) == false) {
            return name;
        }

        return CLAZZ;
    }

    public String getName() {
        return name;
    }

    public abstract boolean lock(String key);
}
