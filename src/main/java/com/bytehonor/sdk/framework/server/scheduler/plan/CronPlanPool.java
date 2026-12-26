package com.bytehonor.sdk.framework.server.scheduler.plan;

import java.time.LocalDateTime;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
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

    private static final int THREADS = 2;

    private static final String NAMED = "cron-plan-task";

    private static final Set<String> RUNNING = ConcurrentHashMap.newKeySet();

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
     * @param plan
     * @param ldt
     */
    public static void run(CronPlan plan, LocalDateTime ldt) {
        Tools.requireNonNull(plan, "plan");
        Tools.requireNonNull(ldt, "ldt");

        String name = plan.getClass().getSimpleName();
        if (RUNNING.add(name) == false) {
            LOG.warn("name:{} still running, skip duplicate run", name);
            return;
        }
        LOG.info("name:{} run", name);

        try {
            SafeTask task = plan.create(ldt);
            add(new SafeTask() {

                @Override
                public void handle() {
                    try {
                        // 实际开始执行时记录
                        CronPlanRunRecordCache.add(name);
                        task.handle();
                    } catch (Exception e) {
                        LOG.error("name:{} execute error", name, e);
                    } finally {
                        RUNNING.remove(name);
                    }
                }
            });
        } catch (RuntimeException e) {
            RUNNING.remove(name);
            throw e;
        }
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
