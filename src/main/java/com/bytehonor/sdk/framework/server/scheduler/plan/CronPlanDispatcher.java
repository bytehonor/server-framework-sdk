package com.bytehonor.sdk.framework.server.scheduler.plan;

import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.lang.thread.SafeTask;
import com.bytehonor.sdk.framework.lang.thread.Sleep;
import com.bytehonor.sdk.framework.server.scheduler.plan.lock.CronPlanLocker;

/**
 * @author lijianqiang
 *
 */
public class CronPlanDispatcher extends SafeTask {

    private static final Logger LOG = LoggerFactory.getLogger(CronPlanDispatcher.class);

    private final CronPlanLocker locker;

    private CronPlanDispatcher(CronPlanLocker locker) {
        this.locker = locker;
    }

    public static CronPlanDispatcher of(CronPlanLocker locker) {
        Tools.requireNonNull(locker, "locker");

        return new CronPlanDispatcher(locker);
    }

    @Override
    public final void handle() {
        Sleep.rand(1, 9);

        LocalDateTime ldt = LocalDateTime.now();

        // 检查锁
        if (locker.accept(ldt) == false) {
            return;
        }

        // 列出允许计划
        List<CronPlan> plans = CronPlanRegistry.listPlanPlay();
        if (plans.isEmpty()) {
            LOG.debug("plans isEmpty");
            return;
        }

        for (CronPlan plan : plans) {
            String name = plan.getClass().getSimpleName();
            try {
                // 检查时间
                if (plan.accept(ldt) == false) {
                    continue;
                }

                // 执行
                CronPlanPool.run(plan, ldt);
            } catch (Exception e) {
                LOG.error("plan:{} dispatch error", name, e);
            }
        }
    }

}
