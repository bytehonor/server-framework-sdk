package com.bytehonor.sdk.framework.server.scheduler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.bytehonor.sdk.framework.lang.thread.SafeTask;
import com.bytehonor.sdk.framework.server.scheduler.plan.AbstractCronPlan;
import com.bytehonor.sdk.framework.server.scheduler.plan.CronPlanTrigger;
import com.bytehonor.sdk.framework.server.scheduler.plan.time.TimeGroup;

public class CronPlanTriggerTest {

    static class BlockingPlan extends AbstractCronPlan {

        private final CountDownLatch started = new CountDownLatch(1);

        private final CountDownLatch release = new CountDownLatch(1);

        private final AtomicInteger creates = new AtomicInteger();

        @Override
        public TimeGroup group() {
            return TimeGroup.builder().every().build();
        }

        @Override
        public SafeTask create(LocalDateTime ldt) {
            creates.incrementAndGet();
            return new SafeTask() {

                @Override
                public void handle() {
                    started.countDown();
                    try {
                        release.await(5, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
            };
        }
    }

    @Test
    public void duplicateRunShouldBeSkippedWhileRunning() throws InterruptedException {
        BlockingPlan plan = new BlockingPlan();

        CronPlanTrigger.forceRun(plan, LocalDateTime.now());
        assertTrue(plan.started.await(5, TimeUnit.SECONDS));

        CronPlanTrigger.forceRun(plan, LocalDateTime.now());
        assertEquals(1, plan.creates.get());

        plan.release.countDown();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (plan.creates.get() == 1 && System.nanoTime() < deadline) {
            CronPlanTrigger.forceRun(plan, LocalDateTime.now());
            if (plan.creates.get() > 1) {
                break;
            }
            Thread.sleep(10L);
        }

        assertEquals(2, plan.creates.get());
    }
}
