package com.bytehonor.sdk.framework.server.scheduler;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.thread.Sleep;
import com.bytehonor.sdk.framework.server.scheduler.group.ClusterGroup;
import com.bytehonor.sdk.framework.server.scheduler.work.SafeWork;
import com.bytehonor.sdk.framework.server.scheduler.group.lock.ClusterGroupLocker;

@Tag("slow")
public class ClusterGroupSchedulerTest {

private static final Logger LOG = LoggerFactory.getLogger(ClusterGroupSchedulerTest.class);
    
    @Test
    public void test() {
        SafeWork task = new SafeWork() {

            @Override
            public long intervals() {
                return 1000L;
            }

            @Override
            public void handle() {
                LOG.info("work run");
            }
            
        };
        
        ClusterGroup group = new ClusterGroup() {

            @Override
            public String subject() {
                return "ClusterGroup";
            }
            
        };
        
        group.add(task);
        
        String server = "test";
        ClusterGroupLocker locker = new ClusterGroupLocker() {
            
            @Override
            public boolean lock(String key, String value, long millis) {
                return true;
            }
            
            @Override
            public String which(String key) {
                return server;
            }
            
            @Override
            public void expireAt(String key, long timestamp) {
                
            }
        };
        
        ClusterGroupScheduler.starter(server, locker).add(group).start();
        
        Sleep.millis(60000L);
    }

}
