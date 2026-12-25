package com.bytehonor.sdk.framework.server.scheduler;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.bytehonor.sdk.framework.lang.thread.SafeTask;
import com.bytehonor.sdk.framework.server.scheduler.group.ClusterGroupPool;
import com.bytehonor.sdk.framework.server.scheduler.plan.CronPlanPool;
import com.bytehonor.sdk.framework.server.scheduler.work.NodeWorkPool;

/**
 * 三类任务专属池隔离测试：各自 2 条业务线程、线程名独立、daemon 线程、并发度为 2。
 */
public class SchedulerPoolIsolationTest {

    @Test
    public void poolsShouldBeSeparated() {
        assertNotSame(NodeWorkPool.executor(), ClusterGroupPool.executor());
    }

    @Test
    public void cronPlanPoolShouldUseTwoThreads() throws Exception {
        assertPool("cron-plan-task", task -> CronPlanPool.add(new SafeTask() {

            @Override
            public void handle() {
                task.run();
            }
        }));
    }

    @Test
    public void nodeWorkPoolShouldUseTwoThreads() throws Exception {
        assertPool("node-work-task", NodeWorkPool.executor()::execute);
    }

    @Test
    public void clusterGroupPoolShouldUseTwoThreads() throws Exception {
        assertPool("cluster-group-task", ClusterGroupPool.executor()::execute);
    }

    private void assertPool(String threadPrefix, Consumer<Runnable> submit) throws Exception {
        final int threads = 2;
        CountDownLatch started = new CountDownLatch(threads);
        CountDownLatch release = new CountDownLatch(1);
        AtomicReference<String> threadName = new AtomicReference<String>();
        AtomicReference<Boolean> daemon = new AtomicReference<Boolean>();

        for (int i = 0; i < threads; i++) {
            submit.accept(() -> {
                threadName.set(Thread.currentThread().getName());
                daemon.set(Thread.currentThread().isDaemon());
                started.countDown();
                try {
                    release.await(2L, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        }
        try {
            assertTrue(started.await(2L, TimeUnit.SECONDS), threadPrefix + " should run 2 tasks concurrently");
            assertTrue(threadName.get().startsWith(threadPrefix + "-"), "unexpected thread:" + threadName.get());
            assertTrue(daemon.get(), "thread should be daemon");
        } finally {
            release.countDown();
        }
    }
}
