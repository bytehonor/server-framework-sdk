package com.bytehonor.sdk.framework.server.scheduler.plan;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.core.CollectionKit;
import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.lang.thread.SafeTask;
import com.bytehonor.sdk.framework.server.scheduler.plan.cache.CronPlanRunRecordCache;

/**
 * CronPlan 触发入口：负责时间匹配、在途去重与提交执行。
 * <ul>
 * <li>{@link #trigger(List, LocalDateTime)} /
 * {@link #trigger(CronPlan, LocalDateTime)}：按时间匹配后提交执行，单个计划异常不影响其他计划；</li>
 * <li>{@link #forceRun(CronPlan, LocalDateTime)}：跳过时间匹配直接提交，供管理端手动执行或测试使用；</li>
 * <li>同名计划仍在执行时，重复触发会被跳过；执行记录在实际开始执行时写入。</li>
 * </ul>
 */
public final class CronPlanTrigger {

    private static final Logger LOG = LoggerFactory.getLogger(CronPlanTrigger.class);

    private static final Set<String> RUNNING = ConcurrentHashMap.newKeySet();

    private CronPlanTrigger() {
    }

    /**
     * 匹配给定计划列表并逐个触发；单个计划异常只记录日志，不中断后续计划。
     *
     * @param plans 待匹配计划，允许为空
     * @param ldt   当前调度时间
     */
    public static void trigger(List<CronPlan> plans, LocalDateTime ldt) {
        Tools.requireNonNull(ldt, "ldt");

        if (CollectionKit.isEmpty(plans)) {
            LOG.debug("plans isEmpty");
            return;
        }

        for (CronPlan plan : plans) {
            if (accept(plan, ldt)) {
                submit(plan, ldt);
            }
        }
    }

    public static boolean accept(CronPlan plan, LocalDateTime ldt) {
        try {
            return plan.accept(ldt);
        } catch (Exception e) {
            LOG.error("plan:{} accept error", plan.getClass().getSimpleName(), e);
            return false;
        }
    }

    /**
     * 跳过时间匹配直接提交执行；仍走执行中防重入与执行记录。
     *
     * @param plan 计划
     * @param ldt  执行时间
     */
    public static void forceRun(CronPlan plan, LocalDateTime ldt) {
        Tools.requireNonNull(plan, "plan");
        Tools.requireNonNull(ldt, "ldt");

        submit(plan, ldt);
    }

    private static void submit(CronPlan plan, LocalDateTime ldt) {
        String name = plan.getClass().getSimpleName();
        if (RUNNING.add(name) == false) {
            LOG.warn("name:{} still running, skip duplicate run", name);
            return;
        }
        LOG.info("name:{} run", name);

        try {
            SafeTask task = plan.create(ldt);
            CronPlanPool.add(new SafeTask() {

                @Override
                public void handle() {
                    try {
                        // 实际开始执行时记录
                        CronPlanRunRecordCache.add(name);
                        task.handle();
                    } catch (Exception e) {
                        LOG.error("name:{} execute error", name, e);
                    } finally {
                        RUNNING.remove(name);
                    }
                }
            });
        } catch (RuntimeException e) {
            RUNNING.remove(name);
            throw e;
        }
    }
}
