package com.bytehonor.sdk.framework.server.scheduler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.bytehonor.sdk.framework.lang.thread.SafeTask;
import com.bytehonor.sdk.framework.server.scheduler.plan.AbstractCronPlan;
import com.bytehonor.sdk.framework.server.scheduler.plan.CronPlanTrigger;
import com.bytehonor.sdk.framework.server.scheduler.plan.cache.CronPlanRunRecordCache;
import com.bytehonor.sdk.framework.server.scheduler.plan.time.TimeGroup;

public class CronPlanTriggerTest {

    private static SafeTask noopTask() {
        return new SafeTask() {

            @Override
            public void handle() {
            }
        };
    }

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

    static class MatchPlan extends AbstractCronPlan {

        @Override
        public TimeGroup group() {
            return TimeGroup.builder().minutes(5).build();
        }

        @Override
        public SafeTask create(LocalDateTime ldt) {
            return noopTask();
        }
    }

    static class BrokenGroupPlan extends AbstractCronPlan {

        @Override
        public TimeGroup group() {
            throw new IllegalStateException("broken group");
        }

        @Override
        public SafeTask create(LocalDateTime ldt) {
            return noopTask();
        }
    }

    static class FailingTaskPlan extends AbstractCronPlan {

        private final CountDownLatch executed = new CountDownLatch(1);

        @Override
        public TimeGroup group() {
            return TimeGroup.builder().every().build();
        }

        @Override
        public SafeTask create(LocalDateTime ldt) {
            return new SafeTask() {

                @Override
                public void handle() {
                    executed.countDown();
                    throw new IllegalStateException("boom");
                }
            };
        }
    }

    static class CreateOnceFailsPlan extends AbstractCronPlan {

        private final AtomicInteger creates = new AtomicInteger();

        @Override
        public TimeGroup group() {
            return TimeGroup.builder().every().build();
        }

        @Override
        public SafeTask create(LocalDateTime ldt) {
            if (creates.incrementAndGet() == 1) {
                throw new IllegalStateException("create failed");
            }
            return noopTask();
        }
    }

    @Test
    public void duplicateSubmitShouldBeSkippedWithinLockWindow() throws InterruptedException {
        BlockingPlan plan = new BlockingPlan();

        CronPlanTrigger.submit(plan, LocalDateTime.now());
        assertTrue(plan.started.await(5, TimeUnit.SECONDS));

        CronPlanTrigger.submit(plan, LocalDateTime.now());
        assertEquals(1, plan.creates.get());

        plan.release.countDown();
        // 任务结束与否不影响 15 秒锁窗口，锁内再次提交仍跳过
        CronPlanTrigger.submit(plan, LocalDateTime.now());
        assertEquals(1, plan.creates.get());
    }

    @Test
    public void acceptShouldMatchTimeAndSwallowErrors() {
        MatchPlan plan = new MatchPlan();

        assertTrue(CronPlanTrigger.accept(plan, LocalDateTime.of(2026, 1, 1, 10, 5)));
        assertEquals(false, CronPlanTrigger.accept(plan, LocalDateTime.of(2026, 1, 1, 10, 6)));

        assertEquals(false, CronPlanTrigger.accept(new BrokenGroupPlan(), LocalDateTime.of(2026, 1, 1, 10, 5)));
    }

    @Test
    public void recordShouldBeWrittenWhenSubmittedEvenIfTaskFails() throws InterruptedException {
        FailingTaskPlan plan = new FailingTaskPlan();

        CronPlanTrigger.submit(plan, LocalDateTime.now());

        assertTrue(plan.executed.await(5, TimeUnit.SECONDS));
        assertTrue(CronPlanRunRecordCache.get("FailingTaskPlan") != null);
    }

    @Test
    public void createFailureShouldBeSwallowedWithoutRecord() {
        CreateOnceFailsPlan plan = new CreateOnceFailsPlan();

        CronPlanTrigger.submit(plan, LocalDateTime.now());
        assertNull(CronPlanRunRecordCache.get("CreateOnceFailsPlan"));
        assertEquals(1, plan.creates.get());

        // 提交失败仍占用 15 秒锁，锁窗口内重试被跳过
        CronPlanTrigger.submit(plan, LocalDateTime.now());
        assertEquals(1, plan.creates.get());
    }
}
