package com.bytehonor.sdk.framework.server.scheduler;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.thread.Sleep;
import com.bytehonor.sdk.framework.server.scheduler.work.SafeWork;

@Tag("slow")
public class NodeWorkSchedulerTest {

    private static final Logger LOG = LoggerFactory.getLogger(NodeWorkSchedulerTest.class);
    
    @Test
    public void test() {
        SafeWork work = new SafeWork() {

            @Override
            public long intervals() {
                return 1000L;
            }

            @Override
            public void handle() {
                LOG.info("handle");
            }
            
        };
        
        NodeWorkScheduler.starter().add(work).start();
        
        Sleep.millis(9000L);
    }

}
