package com.bytehonor.sdk.framework.server.scheduler.work;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.constant.TimeConstants;
import com.bytehonor.sdk.framework.lang.thread.Sleep;
import com.bytehonor.sdk.framework.server.scheduler.NodeWorkScheduler;

@Tag("slow")
public class SafeWorkTest {

    private static final Logger LOG = LoggerFactory.getLogger(SafeWorkTest.class);

    @Test
    public void test() {

        SafeWork work1 = new SafeWork() {

            @Override
            public long intervals() {
                return TimeConstants.SECOND * 5;
            }

            @Override
            public void handle() {
                LOG.info("job1 begin");
                Sleep.millis(TimeConstants.SECOND * 2);
                LOG.info("job1 end");

            }
        };
        SafeWork work2 = new SafeWork() {

            @Override
            public long intervals() {

                return TimeConstants.SECOND * 30;
            }

            @Override
            public void handle() {
                LOG.info("job2 begin");
                Sleep.millis(TimeConstants.SECOND * 15);
                LOG.info("job2 end");

            }
        };

        NodeWorkScheduler.starter().add(work1).add(work2).start();

        Sleep.millis(TimeConstants.MINUTE * 20);
    }

}
