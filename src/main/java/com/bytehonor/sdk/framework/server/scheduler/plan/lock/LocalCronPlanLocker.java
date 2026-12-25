package com.bytehonor.sdk.framework.server.scheduler.plan.lock;

import java.time.Duration;

import com.bytehonor.sdk.framework.lang.cache.SpringLocker;

public class LocalCronPlanLocker extends CronPlanLocker {

    private final SpringLocker locker;
    
    public LocalCronPlanLocker() {
        this.locker = new SpringLocker(1024, Duration.ofMinutes(3L));
    }
    @Override
    public boolean lock(String key) {
        return locker.lock(key);
    }

}
