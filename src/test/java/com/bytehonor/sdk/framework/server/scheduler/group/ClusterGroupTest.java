package com.bytehonor.sdk.framework.server.scheduler.group;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.constant.TimeConstants;
import com.bytehonor.sdk.framework.lang.thread.Sleep;
import com.bytehonor.sdk.framework.server.scheduler.group.lock.ClusterGroupLocker;
import com.bytehonor.sdk.framework.server.scheduler.work.SafeWork;


@Tag("slow")
public class ClusterGroupTest {

    private static final Logger LOG = LoggerFactory.getLogger(ClusterGroupTest.class);

    @Test
    public void test() {
        ClusterGroupLocker locker = new ClusterGroupLocker() {

            private Map<String, String> map = new HashMap<String, String>();

            @Override
            public boolean lock(String key, String value, long millis) {
                map.put(key, value);
                return true;
            }

            @Override
            public String which(String key) {
                return map.get(key);
            }

            @Override
            public void expireAt(String key, long timestamp) {

            }
        };

        SafeWork work1 = new SafeWork() {

            @Override
            public long intervals() {

                return TimeConstants.SECOND * 10;
            }

            @Override
            public void handle() {
                LOG.info("job1 begin");
                Sleep.millis(TimeConstants.SECOND * 5);
                LOG.info("job1 end");

            }
        };
        
        SafeWork work2 = new SafeWork() {

            @Override
            public long intervals() {

                return TimeConstants.SECOND * 15;
            }

            @Override
            public void handle() {
                LOG.info("job2 begin");
                Sleep.millis(TimeConstants.SECOND * 10);
                LOG.info("job2 end");

            }
        };
        
        ClusterGroup group = new ClusterGroup() {

            @Override
            public String subject() {
                return "ClusterWork1";
            }
            
        };
        
        group.add(work1);
        group.add(work2);

        ClusterGroupManager factory = new ClusterGroupManager(TimeConstants.SECOND);
        factory.add(group);
        factory.init("testname", locker);
        
        factory.play();

        Sleep.millis(TimeConstants.MINUTE * 20);
    }
}
