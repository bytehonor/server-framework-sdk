package com.bytehonor.sdk.framework.server.scheduler.group;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.Test;

import com.bytehonor.sdk.framework.server.scheduler.group.lock.ClusterGroupLocker;
import com.bytehonor.sdk.framework.server.scheduler.work.SafeWork;

/**
 * 集群组租约测试：覆盖重启接管、被抢后停止本地 works 并允许重新竞争、key 过期占回、占回竞态。
 */
public class ClusterGroupManagerTest {

    private static class FakeLocker implements ClusterGroupLocker {

        final Map<String, String> keys = new ConcurrentHashMap<String, String>();

        final AtomicInteger expireCalls = new AtomicInteger(0);

        /**
         * 为 true 时下一次 lock 会写入其他节点并返回 false，模拟 which 判空后、lock 前被抢走。
         */
        final AtomicBoolean stealBeforeNextLock = new AtomicBoolean(false);

        @Override
        public boolean lock(String key, String value, long millis) {
            if (stealBeforeNextLock.compareAndSet(true, false)) {
                keys.put(key, "server-b");
                return false;
            }
            return keys.putIfAbsent(key, value) == null;
        }

        @Override
        public String which(String key) {
            return keys.get(key);
        }

        @Override
        public void expireAt(String key, long timestamp) {
            if (keys.containsKey(key)) {
                expireCalls.incrementAndGet();
            }
        }
    }

    private static class CountingWork extends SafeWork {

        final AtomicInteger runs = new AtomicInteger(0);

        @Override
        public long intervals() {
            return 30L;
        }

        @Override
        public void handle() {
            runs.incrementAndGet();
        }
    }

    private static ClusterGroup group(String subject, SafeWork work) {
        ClusterGroup group = new ClusterGroup() {

            @Override
            public String subject() {
                return subject;
            }
        };
        group.add(work);
        return group;
    }

    private static void waitUntil(BooleanSupplier condition, long timeoutMillis) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(10L);
        }
        assertTrue(condition.getAsBoolean(), "condition not satisfied in " + timeoutMillis + "ms");
    }

    private static void stopQuietly(ClusterGroupManager factory) {
        String current = factory.currentSubject();
        if (current.isEmpty() == false) {
            factory.release(current);
        }
    }

    private static void assertWorksStopped(CountingWork work) throws InterruptedException {
        Thread.sleep(80L);
        int snapshot = work.runs.get();
        Thread.sleep(120L);
        assertEquals(snapshot, work.runs.get());
    }

    @Test
    public void restartedNodeShouldReuseOwnLeaseImmediately() throws Exception {
        FakeLocker locker = new FakeLocker();
        // 模拟同节点重启：Redis 中仍是本节点 id，TTL 未过期
        locker.keys.put("subject-1", "server-a");
        CountingWork work = new CountingWork();
        ClusterGroupManager factory = new ClusterGroupManager(2000L);
        factory.add(group("subject-1", work));
        factory.init("server-a", locker);
        try {
            factory.play();

            assertEquals("subject-1", factory.currentSubject());
            assertTrue(locker.expireCalls.get() >= 1);
            waitUntil(() -> work.runs.get() >= 1, 1500L);
        } finally {
            stopQuietly(factory);
        }
    }

    @Test
    public void lostLeaseShouldStopLocalWorksAndAllowReacquire() throws Exception {
        FakeLocker locker = new FakeLocker();
        CountingWork work = new CountingWork();
        ClusterGroupManager factory = new ClusterGroupManager(2000L);
        factory.add(group("subject-1", work));
        factory.init("server-a", locker);
        try {
            factory.play();
            assertEquals("subject-1", factory.currentSubject());
            waitUntil(() -> work.runs.get() >= 1, 1500L);

            // 其他节点接管租约
            locker.keys.put("subject-1", "server-b");
            factory.play();

            assertEquals("", factory.currentSubject());
            assertWorksStopped(work);

            // 对方释放后，下一轮可重新竞争
            locker.keys.remove("subject-1");
            factory.play();
            assertEquals("subject-1", factory.currentSubject());
            waitUntil(() -> work.runs.get() >= 1, 1500L);
        } finally {
            stopQuietly(factory);
        }
    }

    @Test
    public void expiredLeaseWithoutOtherOwnerShouldBeReacquiredWithoutStoppingWorks() throws Exception {
        FakeLocker locker = new FakeLocker();
        CountingWork work = new CountingWork();
        ClusterGroupManager factory = new ClusterGroupManager(2000L);
        factory.add(group("subject-1", work));
        factory.init("server-a", locker);
        try {
            factory.play();
            waitUntil(() -> work.runs.get() >= 1, 1500L);
            int before = work.runs.get();

            // 模拟 key 恰好过期（Redis 重启/过期/续约静默失败），但没有其他节点持有
            locker.keys.remove("subject-1");
            factory.play();

            assertEquals("subject-1", factory.currentSubject());
            assertEquals("server-a", locker.keys.get("subject-1"));
            waitUntil(() -> work.runs.get() > before, 1500L);
        } finally {
            stopQuietly(factory);
        }
    }

    @Test
    public void stolenDuringReclaimShouldReleaseLocalWorks() throws Exception {
        FakeLocker locker = new FakeLocker();
        CountingWork work = new CountingWork();
        ClusterGroupManager factory = new ClusterGroupManager(2000L);
        factory.add(group("subject-1", work));
        factory.init("server-a", locker);
        try {
            factory.play();
            waitUntil(() -> work.runs.get() >= 1, 1500L);

            // key 过期，keepAlive 读到 which=null 后、lock 前被其他节点抢走
            locker.keys.remove("subject-1");
            locker.stealBeforeNextLock.set(true);
            factory.play();

            assertEquals("", factory.currentSubject());
            assertEquals("server-b", locker.keys.get("subject-1"));
            assertWorksStopped(work);
        } finally {
            stopQuietly(factory);
        }
    }
}
