package com.bytehonor.sdk.framework.server.scheduler;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.constant.TimeConstants;
import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.lang.thread.ThreadPoolBuilder;
import com.bytehonor.sdk.framework.server.scheduler.plan.CronPlan;
import com.bytehonor.sdk.framework.server.scheduler.plan.CronPlanDispatcher;
import com.bytehonor.sdk.framework.server.scheduler.plan.CronPlanRegistry;
import com.bytehonor.sdk.framework.server.scheduler.plan.CronPlanTrigger;
import com.bytehonor.sdk.framework.server.scheduler.plan.CronPlanStatus;
import com.bytehonor.sdk.framework.server.scheduler.plan.cache.CronPlanPauseCache;
import com.bytehonor.sdk.framework.server.scheduler.plan.lock.CronPlanLocker;
import com.bytehonor.sdk.framework.server.scheduler.plan.lock.LocalCronPlanLocker;
import com.bytehonor.sdk.framework.server.scheduler.plan.util.CronPlanDelayUtils;

/**
 * <pre>
 * CronPlan 调度器：集群内每分钟只由一个节点执行的计划任务
 * 
 * 1 条专属定时 tick 线程（cron-plan-tick）负责派发，业务任务由 CronPlanPool（2 条线程）执行
 * 
 * </pre>
 * 
 * @author lijianqiang
 *
 */
public final class CronPlanScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(CronPlanScheduler.class);

    private final AtomicBoolean started;
    private final ScheduledExecutorService tick;

    private CronPlanScheduler() {
        this.started = new AtomicBoolean(false);
        this.tick = ThreadPoolBuilder.scheduleSingle("cron-plan-tick");
    }

    private static class LazyHolder {
        private static final CronPlanScheduler SINGLE = new CronPlanScheduler();
    }

    private static CronPlanScheduler self() {
        return LazyHolder.SINGLE;
    }

    public static void start() {
        start(0);
    }

    public static void start(int secondAt) {
        start(secondAt, new LocalCronPlanLocker());
    }

    public static void start(CronPlanLocker locker) {
        start(0, locker);
    }

    public static void start(int secondAt, CronPlanLocker locker) {
        Tools.requireNonNull(locker, "locker");
        self().doStart(secondAt, locker);
    }

    private void doStart(int secondAt, CronPlanLocker locker) {
        if (started.compareAndSet(false, true) == false) {
            LOG.warn("CronPlanScheduler already started, ignore duplicate start");
            return;
        }

        long delayMillis = CronPlanDelayUtils.delayMillis(secondAt);
        LOG.info("locker:{}, delayMillis:{}, secondAt:{}", locker.getName(), delayMillis, secondAt);
        tick.scheduleAtFixedRate(CronPlanDispatcher.of(locker), delayMillis, TimeConstants.MINUTE,
                TimeUnit.MILLISECONDS);
    }

    public static List<CronPlanStatus> plans() {
        return CronPlanRegistry.listPlanStatus();
    }

    public static CronPlanStatus detail(String name) {
        return CronPlanRegistry.getPlanStatus(name);
    }

    public static void add(CronPlan plan) {
        CronPlanRegistry.add(plan);
    }

    public static void pause(String name) {
        CronPlanPauseCache.pause(name);
    }

    public static void play(String name) {
        CronPlanPauseCache.play(name);
    }

    public static void run(String name) {
        CronPlan plan = CronPlanRegistry.required(name);
        CronPlanTrigger.forceRun(plan, LocalDateTime.now());
    }

    public static void print(String name) {
        CronPlan plan = CronPlanRegistry.required(name);
        plan.print();
    }
}
