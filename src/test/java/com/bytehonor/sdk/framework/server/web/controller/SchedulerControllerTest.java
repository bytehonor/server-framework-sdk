package com.bytehonor.sdk.framework.server.web.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.bytehonor.sdk.framework.lang.thread.SafeTask;
import com.bytehonor.sdk.framework.server.scheduler.CronPlanScheduler;
import com.bytehonor.sdk.framework.server.scheduler.plan.AbstractCronPlan;
import com.bytehonor.sdk.framework.server.scheduler.plan.time.TimeGroup;

/**
 * SchedulerController 的 @PathVariable 参数名必须不依赖编译期 -parameters 也能解析。
 */
public class SchedulerControllerTest {

    public static class SdkTestPlan extends AbstractCronPlan {

        private final TimeGroup group = TimeGroup.builder().every().build();

        @Override
        public TimeGroup group() {
            return group;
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

    private static final String PLAN = SdkTestPlan.class.getSimpleName();

    private static MockMvc mockMvc;

    @BeforeAll
    public static void setUp() {
        CronPlanScheduler.add(new SdkTestPlan());
        mockMvc = MockMvcBuilders.standaloneSetup(new SchedulerController()).build();
    }

    @Test
    public void pathVariableEndpointsShouldResolve() throws Exception {
        for (String action : new String[] { "detail", "pause", "play", "run", "print" }) {
            MvcResult result = mockMvc.perform(get("/actuator/scheduler/" + action + "/" + PLAN)).andReturn();
            assertEquals(200, result.getResponse().getStatus(), action + " failed:" + result.getResolvedException());
        }
    }
}
