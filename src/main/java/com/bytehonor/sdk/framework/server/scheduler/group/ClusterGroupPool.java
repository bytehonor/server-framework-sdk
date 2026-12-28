package com.bytehonor.sdk.framework.server.scheduler.group;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * ClusterGroup 类型专属执行池。
 * <p>
 * 固定 2 条 daemon 线程，承载持有 group 内的全部
 * {@link com.bytehonor.sdk.framework.server.scheduler.work.SafeWork} 执行（组内 work
 * 自带间隔，固定速率调度），类型内共享、与其他类型隔离；不含租约 tick 线程。
 * </p>
 *
 * @author lijianqiang
 */
public final class ClusterGroupPool {

    private static final int THREADS = 2;
    private static final String NAME = "cluster-group-task";

    private final ScheduledExecutorService executor;

    private ClusterGroupPool() {
        this.executor = create();
    }

    private static class LazyHolder {
        private static final ClusterGroupPool SINGLE = new ClusterGroupPool();
    }

    private static ClusterGroupPool self() {
        return LazyHolder.SINGLE;
    }

    /**
     * 返回本类型专属执行池。
     *
     * @return 调度线程池
     */
    public static ScheduledExecutorService executor() {
        return self().executor;
    }

    private static ScheduledExecutorService create() {
        AtomicInteger seq = new AtomicInteger(1);
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable, NAME + "-" + seq.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        };
        ScheduledThreadPoolExecutor executor = new ScheduledThreadPoolExecutor(THREADS, factory);
        // 失锁停止 works 时及时清理已取消的周期任务
        executor.setRemoveOnCancelPolicy(true);
        return executor;
    }
}
