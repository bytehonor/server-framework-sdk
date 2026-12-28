package com.bytehonor.sdk.framework.server.scheduler.group;

import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.server.scheduler.work.SafeWork;
import com.bytehonor.sdk.framework.server.scheduler.work.SafeWorkSet;

/**
 * 集群任务分组抽象，按主题组织一组 {@link SafeWork}。
 * 
 * @author lijianqiang
 */
public abstract class ClusterGroup {

    private final SafeWorkSet workSet;

    public ClusterGroup() {
        this.workSet = new SafeWorkSet(ClusterGroupPool.executor());
    }

    /**
     * 向当前分组添加一个任务。
     * 
     * @param work 任务实例
     * @return 当前分组实例
     */
    public final ClusterGroup add(SafeWork work) {
        Tools.requireNonNull(work, "work");

        workSet.add(work);
        return this;
    }

    /**
     * 返回当前任务组的名称（集群组租约的 key）。
     * 
     * @return 组名
     */
    public abstract String name();

    /**
     * 启动当前分组内的全部任务。
     */
    public final void start() {
        this.workSet.start();
    }

    /**
     * 停止当前分组内已调度的全部任务（失去集群租约时调用）。
     */
    public final void stop() {
        this.workSet.stop();
    }
}
