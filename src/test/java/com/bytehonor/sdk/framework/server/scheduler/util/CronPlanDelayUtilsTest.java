package com.bytehonor.sdk.framework.server.scheduler.util;

import java.time.LocalTime;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.thread.Sleep;
import com.bytehonor.sdk.framework.server.scheduler.plan.util.CronPlanDelayUtils;

@Tag("slow")
public class CronPlanDelayUtilsTest {

    private static final Logger LOG = LoggerFactory.getLogger(CronPlanDelayUtilsTest.class);

    @Test
    public void test() {
        for (int i = 0; i < 60; i++) {
            LOG.info("secondNow:{}", LocalTime.now().getSecond());
            long delayMillis = CronPlanDelayUtils.delayMillis(i);
            Sleep.millis(delayMillis);
            LOG.info("i:{}, {}, {}", i, CronPlanDelayUtils.delaySeconds(i), delayMillis);
        }
    }

}
