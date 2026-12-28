package com.bytehonor.sdk.framework.server.scheduler.work;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * NodeWork 类型专属调度池。
 * <p>
 * 固定 2 条 daemon 定时线程，类型内所有单机 {@link SafeWork} 共享，与其他类型隔离。
 * 每个 SafeWork 自带 {@link SafeWork#intervals()} 间隔，不需要独立的 tick 线程。
 * </p>
 *
 * @author lijianqiang
 */
public final class NodeWorkPool {

    private static final int THREADS = 2;
    private static final String NAME = "node-work-task";

    private final ScheduledExecutorService executor;

    private NodeWorkPool() {
        this.executor = create();
    }

    private static class LazyHolder {
        private static final NodeWorkPool SINGLE = new NodeWorkPool();
    }

    private static NodeWorkPool self() {
        return LazyHolder.SINGLE;
    }

    /**
     * 返回本类型专属调度池。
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
        return new ScheduledThreadPoolExecutor(THREADS, factory);
    }
}
