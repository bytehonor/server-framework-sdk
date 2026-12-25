package com.bytehonor.sdk.framework.server.scheduler;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.bytehonor.sdk.framework.server.scheduler.plan.lock.CronPlanLocker;

/**
 * 回归：CronPlanScheduler 的首次 tick 必须在 delayMillis（毫秒）后触发，不能被当成分钟。
 */
public class CronPlanTickTest {

    @Test
    public void tickShouldFireAfterDelayMillis() throws Exception {
        CountDownLatch fired = new CountDownLatch(1);
        int secondAt = (LocalDateTime.now().getSecond() + 2) % 60;
        CronPlanScheduler.start(secondAt, new CronPlanLocker() {

            @Override
            public boolean lock(String key) {
                fired.countDown();
                return false;
            }
        });
        assertTrue(fired.await(6L, TimeUnit.SECONDS), "CronPlan tick should fire about 2s later");
    }
}
