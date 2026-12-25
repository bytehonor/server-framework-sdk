package com.bytehonor.sdk.framework.server.scheduler;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.constant.TimeConstants;
import com.bytehonor.sdk.framework.lang.thread.Sleep;
import com.bytehonor.sdk.framework.server.scheduler.plan.time.PrintTimePlan;

@Tag("slow")
public class CronPlanSchedulerTest {

    private static final Logger LOG = LoggerFactory.getLogger(CronPlanSchedulerTest.class);

    @Test
    public void testStart() {
        CronPlanScheduler.start();

        CronPlanScheduler.add(new PrintTimePlan());

        Sleep.millis(TimeConstants.MINUTE * 1);

        String name = PrintTimePlan.class.getSimpleName();

        LOG.info("pause");
        CronPlanScheduler.pause(name);

        Sleep.millis(TimeConstants.MINUTE * 1);

        LOG.info("run");
        CronPlanScheduler.run(name);

        Sleep.millis(TimeConstants.MINUTE * 5);

        LOG.info("play");
        CronPlanScheduler.play(name);

        Sleep.millis(TimeConstants.MINUTE * 10);
    }

}
