package com.bytehonor.sdk.framework.server.scheduler.work;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.core.Tools;

/**
 * 维护并启动 {@link ServerWork} 任务集合的工厂类。
 * 
 * @author lijianqiang
 */
public final class ServerWorkFactory {

    private static final Logger LOG = LoggerFactory.getLogger(ServerWorkFactory.class);

    private final List<ServerWork> works;

    private final List<ScheduledFuture<?>> futures;

    public ServerWorkFactory() {
        this.works = new ArrayList<ServerWork>();
        this.futures = new ArrayList<ScheduledFuture<?>>();
    }

    /**
     * 返回当前已注册任务列表。
     * 
     * @return 任务列表
     */
    public List<ServerWork> works() {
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
     * @return 当前工厂，便于链式调用
     */
    public ServerWorkFactory add(ServerWork work) {
        Tools.requireNonNull(work, "work");

        works.add(work);
        return this;
    }

    /**
     * 启动全部已注册任务。先取消旧句柄再重新调度，单个任务失败不影响其余任务。
     */
    public synchronized void play() {
        stop();
        LOG.info("play works:{}", works.size());
        for (ServerWork work : works) {
            try {
                futures.add(work.schedule());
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
