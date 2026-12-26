package com.bytehonor.sdk.framework.server.scheduler.plan;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.lang.util.TimeKit;
import com.bytehonor.sdk.framework.server.scheduler.plan.cache.CronPlanPauseCache;
import com.bytehonor.sdk.framework.server.scheduler.plan.cache.CronPlanRunRecordCache;

/**
 * @author lijianqiang
 *
 */
public final class CronPlanRegistry {

    private static final Logger LOG = LoggerFactory.getLogger(CronPlanRegistry.class);

    private static final ConcurrentHashMap<String, CronPlan> MAP = new ConcurrentHashMap<String, CronPlan>();

    public static void add(CronPlan plan) {
        Tools.requireNonNull(plan, "plan");

        String name = plan.getClass().getSimpleName();
        CronPlan previous = MAP.putIfAbsent(name, plan);
        if (previous != null) {
            throw new IllegalArgumentException("duplicate plan: " + name);
        }
        LOG.info("name:{}", name);
    }

    public static List<CronPlan> listPlanPlay() {
        List<CronPlan> list = new ArrayList<CronPlan>();
        for (Entry<String, CronPlan> item : MAP.entrySet()) {
            if (isPaused(item.getKey())) {
                LOG.warn("name:{} paused", item.getKey());
                continue;
            }
            LOG.debug("name:{} prepare", item.getKey());
            list.add(item.getValue());
        }
        return list;
    }

    public static List<CronPlanStatus> listPlanStatus() {
        List<CronPlanStatus> list = new ArrayList<CronPlanStatus>();
        for (Entry<String, CronPlan> item : MAP.entrySet()) {
            list.add(toStatus(item.getKey()));
        }
        list.sort(new Comparator<CronPlanStatus>() {

            @Override
            public int compare(CronPlanStatus o1, CronPlanStatus o2) {
                return o1.getName().compareTo(o2.getName());
            }
        });
        return list;
    }

    public static CronPlanStatus getPlanStatus(String name) {
        Tools.requireNonNull(name, "name");
        required(name);

        return toStatus(name);
    }

    private static CronPlanStatus toStatus(String name) {
        CronPlanStatus model = new CronPlanStatus(name);
        model.setPaused(isPaused(name));
        Long time = CronPlanRunRecordCache.get(name);
        if (time != null) {
            model.setTime(time);
            model.setDate(TimeKit.format(time));
        }
        return model;
    }

    private static boolean isPaused(String name) {
        return CronPlanPauseCache.isPaused(name);
    }

    public static CronPlan required(String name) {
        Tools.requireNonNull(name, "name");

        CronPlan plan = optional(name);
        if (plan == null) {
            throw new IllegalArgumentException("plan not found: " + name);
        }
        return plan;
    }

    public static CronPlan optional(String name) {
        Tools.requireNonNull(name, "name");

        return MAP.get(name);
    }
}
