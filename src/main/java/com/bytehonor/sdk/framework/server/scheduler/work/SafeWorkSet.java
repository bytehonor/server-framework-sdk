package com.bytehonor.sdk.framework.server.scheduler.work;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.core.Tools;

/**
 * 一组 {@link SafeWork} 的调度生命周期容器：注册、启动（全部调度到所属类型池）、停止。
 * <p>
 * 名称中的 Safe 前缀跟随 {@link SafeWork}，仅表示所装载的任务类型；容器本身不继承
 * {@link com.bytehonor.sdk.framework.lang.thread.SafeTask}，也不表示线程安全。
 * </p>
 * 
 * @author lijianqiang
 */
public final class SafeWorkSet {

    private static final Logger LOG = LoggerFactory.getLogger(SafeWorkSet.class);

    private final ScheduledExecutorService executor;

    private final List<SafeWork> works;

    private final List<ScheduledFuture<?>> futures;

    public SafeWorkSet(ScheduledExecutorService executor) {
        Tools.requireNonNull(executor, "executor");

        this.executor = executor;
        this.works = new ArrayList<SafeWork>();
        this.futures = new ArrayList<ScheduledFuture<?>>();
    }

    /**
     * 返回当前已注册任务列表。
     * 
     * @return 任务列表
     */
    public List<SafeWork> works() {
        return works;
    }

    /**
     * 判断是否未注册任何任务。
     * 
     * @return true 表示为空
     */
    public boolean isEmpty() {
        return works.isEmpty();
    }

    /**
     * 添加一个待调度任务。
     * 
     * @param work 任务实例
     * @return 当前容器，便于链式调用
     */
    public SafeWorkSet add(SafeWork work) {
        Tools.requireNonNull(work, "work");

        works.add(work);
        return this;
    }

    /**
     * 启动全部已注册任务。先取消旧句柄再重新调度，单个任务失败不影响其余任务。
     */
    public synchronized void start() {
        stop();
        LOG.info("start works:{}", works.size());
        for (SafeWork work : works) {
            try {
                futures.add(work.schedule(executor));
            } catch (Exception e) {
                LOG.error("play error, work:{}", work.getClass().getSimpleName(), e);
            }
        }
    }

    /**
     * 取消全部已调度的周期任务；已在执行中的一次任务会执行完再结束（cancel(false) 不中断线程）。
     */
    public synchronized void stop() {
        for (ScheduledFuture<?> future : futures) {
            try {
                future.cancel(false);
            } catch (Exception e) {
                LOG.warn("cancel work future error", e);
            }
        }
        futures.clear();
    }
}
