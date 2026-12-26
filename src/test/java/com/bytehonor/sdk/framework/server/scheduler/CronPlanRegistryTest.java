package com.bytehonor.sdk.framework.server.scheduler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.bytehonor.sdk.framework.lang.thread.SafeTask;
import com.bytehonor.sdk.framework.server.scheduler.plan.AbstractCronPlan;
import com.bytehonor.sdk.framework.server.scheduler.plan.CronPlanRegistry;
import com.bytehonor.sdk.framework.server.scheduler.plan.time.TimeGroup;

public class CronPlanRegistryTest {

    static class RegistryDummyPlan extends AbstractCronPlan {

        @Override
        public TimeGroup group() {
            return TimeGroup.builder().every().build();
        }

        @Override
        public SafeTask create(LocalDateTime ldt) {
            return new SafeTask() {

                @Override
                public void handle() {
                }
            };
        }
    }

    @Test
    public void requiredShouldThrowClearMessageWhenMissing() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> CronPlanRegistry.required("NoSuchPlan"));

        assertEquals("plan not found: NoSuchPlan", error.getMessage());
    }

    @Test
    public void duplicatePlanNameShouldFailFast() {
        CronPlanRegistry.add(new RegistryDummyPlan());
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> CronPlanRegistry.add(new RegistryDummyPlan()));

        assertEquals("duplicate plan: RegistryDummyPlan", error.getMessage());
    }
}
