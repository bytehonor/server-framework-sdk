package com.bytehonor.sdk.framework.server.scheduler.plan.cache;

import java.time.Duration;

import com.bytehonor.sdk.framework.lang.cache.CacheCreator;
import com.bytehonor.sdk.framework.lang.cache.CacheRule;
import com.bytehonor.sdk.framework.lang.core.StringKit;
import com.bytehonor.sdk.framework.lang.core.Tools;
import com.github.benmanes.caffeine.cache.Cache;

public final class CronPlanRunRecordCache {

    private static final int CAPACITY = 4096;

    private final Cache<String, Long> cache;

    private CronPlanRunRecordCache() {
        cache = CacheCreator.build(CacheRule.afterWrite(CAPACITY, 128L * CAPACITY, Duration.ofDays(2L)));
    }

    private static class LazyHolder {
        private static final CronPlanRunRecordCache SINGLE = new CronPlanRunRecordCache();
    }

    private static CronPlanRunRecordCache self() {
        return LazyHolder.SINGLE;
    }

    public static void add(String name) {
        if (StringKit.isEmpty(name)) {
            return;
        }

        // 一个任务最记录最后时间
        self().cache.put(name, System.currentTimeMillis());
    }

    public static Long get(String name) {
        Tools.requireNonNull(name, "name");

        return self().cache.getIfPresent(name);
    }
}
