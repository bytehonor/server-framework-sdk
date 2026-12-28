package com.bytehonor.sdk.framework.server.scheduler.work;

import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.core.StringKit;
import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.lang.thread.SafeTask;

/**
 * 可被调度线程池循环执行的任务基类，由 NodeWork 与 ClusterGroup 共用。
 * <p>
 * 继承 {@link SafeTask}：{@link #handle()} 中抛出的异常仅记录日志、不向外抛出。
 * 名称中的 Safe 只表示这层异常兜底（与 SafeTask 同义），不表示线程安全或幂等。
 * </p>
 * 
 * @author lijianqiang
 */
public abstract class SafeWork extends SafeTask {

    private static final Logger LOG = LoggerFactory.getLogger(SafeWork.class);

    /**
     * 返回任务循环间隔（毫秒）。
     * 
     * 小于 1 表示仅执行一次，不进行周期调度。
     * 
     * @return 循环间隔毫秒数
     */
    public abstract long intervals();

    /**
     * 根据 {@link #intervals()} 的返回值注册调度任务。
     *
     * @param executor 任务所属类型的专属调度池
     * @return 调度句柄，可用于取消周期任务
     */
    public final ScheduledFuture<?> schedule(ScheduledExecutorService executor) {
        Tools.requireNonNull(executor, "executor");

        long intervals = intervals();
        LOG.info("start {}, intervals:{}", thisName(), intervals);

        if (intervals < 1L) {
            return executor.schedule(this, 100L, TimeUnit.MILLISECONDS);
        }
        return executor.scheduleAtFixedRate(this, 100L, intervals, TimeUnit.MILLISECONDS);
    }

    private String thisName() {
        String name = this.getClass().getSimpleName();
        if (StringKit.isEmpty(name)) {
            name = "Anonymous";
        }
        return name;
    }
}
