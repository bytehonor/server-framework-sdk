package com.bytehonor.sdk.framework.server.scheduler.group.lock;

/**
 * 集群组租约存储抽象（服务端提供 Redis 实现）：加锁、查询持有者、续期。
 */
public interface ClusterGroupLocker {

    public boolean lock(String key, String value, long millis);

    public String owner(String key);

    public void expireAt(String key, long timestamp);
}
