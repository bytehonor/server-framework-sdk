package com.bytehonor.sdk.framework.server.scheduler.plan;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.cache.SpringLocker;
import com.bytehonor.sdk.framework.lang.core.CollectionKit;
import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.server.scheduler.plan.cache.CronPlanRunRecordCache;

/**
 * CronPlan 触发入口：负责时间匹配、提交执行与防抖。
 * <ul>
 * <li>{@link #trigger(List, LocalDateTime)}：按时间匹配后逐个提交执行，单个计划异常不影响其他计划；</li>
 * <li>{@link #accept(CronPlan, LocalDateTime)}：时间匹配，异常时返回 false；</li>
 * <li>{@link #submit(CronPlan, LocalDateTime)}：跳过时间匹配直接提交，供管理端手动执行使用；</li>
 * <li>按计划简名加 15 秒进程内锁：短时防抖和重复，锁窗口内重复提交会被跳过，不追踪任务实际耗时与执行结果；</li>
 * <li>提交成功后即写入执行记录，不区分内部执行是否成功；提交异常仅记录日志。</li>
 * </ul>
 */
public final class CronPlanTrigger {

    private static final Logger LOG = LoggerFactory.getLogger(CronPlanTrigger.class);

    private static final SpringLocker LOCKER = new SpringLocker(1024, Duration.ofSeconds(15L));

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

    /**
     * 判断计划在当前时间是否匹配；匹配判断异常时视为不匹配。
     *
     * @param plan 计划
     * @param ldt  调度时间
     * @return 是否匹配
     */
    public static boolean accept(CronPlan plan, LocalDateTime ldt) {
        Tools.requireNonNull(plan, "plan");
        Tools.requireNonNull(ldt, "ldt");

        try {
            return plan.accept(ldt);
        } catch (Exception e) {
            LOG.error("plan:{} accept error", plan.getClass().getSimpleName(), e);
            return false;
        }
    }

    /**
     * 跳过时间匹配，直接提交执行；提交异常仅记录日志，不向调用方抛出。
     *
     * @param plan 计划
     * @param ldt  执行时间
     */
    public static void submit(CronPlan plan, LocalDateTime ldt) {
        Tools.requireNonNull(plan, "plan");
        Tools.requireNonNull(ldt, "ldt");

        String name = plan.getClass().getSimpleName();
        if (LOCKER.lock(name) == false) {
            LOG.warn("name:{} lock failed", name);
            return;
        }
        LOG.info("name:{} run", name);
        try {
            CronPlanPool.add(plan.create(ldt));
            // 提交成功即记录，不追踪内部是否执行成功
            CronPlanRunRecordCache.add(name);
        } catch (Exception e) {
            LOG.error("plan:{} run error", name, e);
        }
    }
}
