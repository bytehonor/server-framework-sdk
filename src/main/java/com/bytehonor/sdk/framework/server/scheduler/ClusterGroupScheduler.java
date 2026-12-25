package com.bytehonor.sdk.framework.server.scheduler;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.constant.TimeConstants;
import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.lang.thread.SafeTask;
import com.bytehonor.sdk.framework.lang.thread.ThreadPoolBuilder;
import com.bytehonor.sdk.framework.server.scheduler.group.ClusterGroup;
import com.bytehonor.sdk.framework.server.scheduler.group.ClusterGroupManager;
import com.bytehonor.sdk.framework.server.scheduler.group.lock.ClusterGroupLocker;

/**
 * <pre>
 * ClusterGroup 调度器：节点竞争持有 group，持有期间执行组内 work
 * 
 * 1 条专属定时 tick 线程（cluster-group-tick）负责租约竞争/续约/失锁释放，
 * 组内 work 由 ClusterGroupPool（2 条线程）执行
 * </pre>
 * 
 * @author lijianqiang
 */
public final class ClusterGroupScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(ClusterGroupScheduler.class);

    private static final long DELAYS = TimeConstants.SECOND * 5;
    private static final long INTERVALS = TimeConstants.MINUTE;

    private final ClusterGroupManager manager;
    private final long delays;
    private final long intervals;
    private final AtomicBoolean started;
    private final ScheduledExecutorService tick;

    private ClusterGroupScheduler() {
        this.manager = new ClusterGroupManager(INTERVALS * 2);
        this.delays = DELAYS;
        this.intervals = INTERVALS;
        this.started = new AtomicBoolean(false);
        this.tick = ThreadPoolBuilder.scheduleSingle("cluster-group-tick");
    }

    private static class LazyHolder {
        private static final ClusterGroupScheduler SINGLE = new ClusterGroupScheduler();
    }

    private static ClusterGroupScheduler self() {
        return LazyHolder.SINGLE;
    }

    private void doStart() {
        if (started.compareAndSet(false, true) == false) {
            LOG.warn("ClusterGroupScheduler already started, ignore duplicate start");
            return;
        }
        tick.scheduleAtFixedRate(new SafeTask() {

            @Override
            public void handle() {
                doHandle();
            }

        }, delays, intervals, TimeUnit.MILLISECONDS);
    }

    private void doHandle() {
        if (manager.isEmpty()) {
            LOG.warn("competitor empty");
            return;
        }
        manager.play();
    }

    public static Starter starter(String server, ClusterGroupLocker locker) {
        return new Starter(server, locker);
    }

    public static class Starter {

        private Starter(String server, ClusterGroupLocker locker) {
            self().manager.init(server, locker);
        }

        public Starter add(ClusterGroup group) {
            Tools.requireNonNull(group, "group");

            self().manager.add(group);
            return this;
        }

        public void start() {
            self().doStart();
        }
    }
}
