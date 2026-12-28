package com.bytehonor.sdk.framework.server.scheduler;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.constant.TimeConstants;
import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.lang.thread.SafeTask;
import com.bytehonor.sdk.framework.server.scheduler.work.NodeWorkPool;
import com.bytehonor.sdk.framework.server.scheduler.work.SafeWork;
import com.bytehonor.sdk.framework.server.scheduler.work.SafeWorkSet;

/**
 * <pre>
 * NodeWork 调度器：单机任务，每个节点各自执行
 * 
 * 无独立 tick，SafeWork 通过自身 intervals() 在 NodeWorkPool（2 条线程）上固定速率执行
 * 
 * </pre>
 * 
 * @author lijianqiang
 */
public final class NodeWorkScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(NodeWorkScheduler.class);

    private static final long DELAYS = TimeConstants.SECOND * 2;
    private static final AtomicBoolean STARTED = new AtomicBoolean(false);

    private final SafeWorkSet workSet;

    private NodeWorkScheduler() {
        this.workSet = new SafeWorkSet(NodeWorkPool.executor());
    }

    private static class LazyHolder {
        private static final NodeWorkScheduler SINGLE = new NodeWorkScheduler();
    }

    private static NodeWorkScheduler self() {
        return LazyHolder.SINGLE;
    }

    private void doStart() {
        NodeWorkPool.executor().schedule(new SafeTask() {

            @Override
            public void handle() {
                doHandle();
            }

        }, DELAYS, TimeUnit.MILLISECONDS);
    }

    private void doHandle() {
        if (workSet.isEmpty()) {
            LOG.warn("worker empty");
            return;
        }

        workSet.start();
    }

    public static Starter starter() {
        return new Starter();
    }

    public static class Starter {

        private Starter() {
        }

        public Starter add(SafeWork work) {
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
