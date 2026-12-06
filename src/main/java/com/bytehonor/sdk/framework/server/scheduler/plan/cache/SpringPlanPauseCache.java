package com.bytehonor.sdk.framework.server.scheduler.plan.cache;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.bytehonor.sdk.framework.lang.core.Tools;

public class SpringPlanPauseCache {

    private static final Set<String> CACHE = ConcurrentHashMap.newKeySet(1024);

    public static void pause(String name) {
        Tools.requireNonNull(name, "name");

        CACHE.add(name);
    }

    public static void play(String name) {
        Tools.requireNonNull(name, "name");

        CACHE.remove(name);
    }

    public static boolean isPaused(String name) {
        Tools.requireNonNull(name, "name");

        return CACHE.contains(name);
    }
}
