package com.bytehonor.sdk.framework.server.scheduler;

import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.constant.TimeConstants;
import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.lang.thread.SafeTask;
import com.bytehonor.sdk.framework.lang.thread.ScheduleTaskPoolExecutor;
import com.bytehonor.sdk.framework.server.scheduler.work.Work;
import com.bytehonor.sdk.framework.server.scheduler.work.WorkSet;

/**
 * <pre>
 * 单点work
 * </pre>
 * 
 * @author lijianqiang
 */
public final class NodeWorkScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(NodeWorkScheduler.class);

    private static final long DELAYS = TimeConstants.SECOND * 2;
    private static final AtomicBoolean STARTED = new AtomicBoolean(false);

    private final WorkSet workSet;

    private NodeWorkScheduler() {
        this.workSet = new WorkSet();
    }

    private static class LazyHolder {
        private static NodeWorkScheduler SINGLE = new NodeWorkScheduler();
    }

    private static NodeWorkScheduler self() {
        return LazyHolder.SINGLE;
    }

    private void doStart() {
        ScheduleTaskPoolExecutor.schedule(new SafeTask() {

            @Override
            public void handle() {
                doHandle();
            }

        }, DELAYS);
    }

    private void doHandle() {
        if (workSet.isEmpty()) {
            LOG.warn("worker empty");
            return;
        }

        workSet.play();
    }

    public static Starter starter() {
        return new Starter();
    }

    public static class Starter {

        private Starter() {
        }

        public Starter add(Work work) {
            Tools.requireNonNull(work, "work");

            self().workSet.add(work);
            return this;
        }

        public void start() {
            if (STARTED.compareAndSet(false, true) == false) {
                LOG.warn("NodeWorkScheduler already started, ignore duplicate start");
                return;
            }
            self().doStart();
        }
    }
}
