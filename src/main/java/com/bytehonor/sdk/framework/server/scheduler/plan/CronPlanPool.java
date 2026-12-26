package com.bytehonor.sdk.framework.server.scheduler.plan;

import java.util.concurrent.ExecutorService;

import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.lang.thread.SafeTask;
import com.bytehonor.sdk.framework.lang.thread.ThreadPoolBuilder;

/**
 * 
 * @author lijianqiang
 *
 */
public class CronPlanPool {

    private static final int THREADS = 2;

    private static final String NAMED = "cron-plan-task";

    private final ExecutorService executor;

    private CronPlanPool() {
        this.executor = ThreadPoolBuilder.build(THREADS, NAMED);
    }

    private static class LazyHolder {
        private static final CronPlanPool SINGLE = new CronPlanPool();
    }

    private static CronPlanPool self() {
        return LazyHolder.SINGLE;
    }

    /**
     * 
     * @param task
     */
    public static void add(SafeTask task) {
        Tools.requireNonNull(task, "task");

        self().executor.execute(task);
    }
}
