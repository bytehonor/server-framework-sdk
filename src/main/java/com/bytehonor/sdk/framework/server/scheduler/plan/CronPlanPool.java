package com.bytehonor.sdk.framework.server.scheduler.plan;

import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.lang.thread.SafeTask;
import com.bytehonor.sdk.framework.lang.thread.ThreadPoolBuilder;
import com.bytehonor.sdk.framework.server.scheduler.plan.cache.CronPlanRunRecordCache;

/**
 * 
 * @author lijianqiang
 *
 */
public class CronPlanPool {

    private static final Logger LOG = LoggerFactory.getLogger(CronPlanPool.class);

    private static final String NAMED = "spring-plan-thread-";

    private final ExecutorService executor;

    private CronPlanPool() {
        this.executor = ThreadPoolBuilder.half(NAMED);
    }

    private static class LazyHolder {
        private static CronPlanPool SINGLE = new CronPlanPool();
    }

    private static CronPlanPool self() {
        return LazyHolder.SINGLE;
    }

    /**
     * @param plan
     * @param ldt
     */
    public static void run(CronPlan plan, LocalDateTime ldt) {
        Tools.requireNonNull(plan, "plan");
        Tools.requireNonNull(ldt, "ldt");

        String name = plan.getClass().getSimpleName();
        LOG.info("name:{} run", name);

        // 加入执行
        add(plan.create(ldt));

        // 加入记录
        CronPlanRunRecordCache.add(name);
    }

    /**
     * 
     * @param task
     */
    public static void add(SafeTask task) {
        Tools.requireNonNull(task, "task");

        self().execute(task);
    }

    private void execute(SafeTask task) {
        executor.execute(task);
    }
}
