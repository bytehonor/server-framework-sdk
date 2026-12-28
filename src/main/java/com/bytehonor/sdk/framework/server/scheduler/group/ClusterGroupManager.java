package com.bytehonor.sdk.framework.server.scheduler.group;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.core.CollectionKit;
import com.bytehonor.sdk.framework.lang.core.StringKit;
import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.server.scheduler.group.lock.ClusterGroupLocker;

/**
 * 集群模式，一个server独占一个group。
 * <p>
 * 设计约束：一个节点同时只持有一个 group；部署节点数 >= group 数，节点数等于 group 数时
 * 单节点宕机其 group 无人接管属预期（扩容出空闲节点后由其竞争接管）。
 * </p>
 * <p>
 * 租约语义：
 * </p>
 * <ul>
 * <li>获取：优先 {@code lock} 抢占；抢占失败但 Redis 中仍是本节点 id（同节点重启遗留租约）时直接接管并续约；</li>
 * <li>续约：{@code owner == server} 时续约；{@code owner == null}（key 过期但未被别人拿走）时当场
 * {@code lock} 原子占回，不停止 works；</li>
 * <li>失锁：{@code owner} 为其他节点（或占回失败）时停止本地已调度的 works、清空 {@code subject}，
 * 下一轮 tick 自由竞争，避免与新持有者重复执行。</li>
 * </ul>
 *
 * @author lijianqiang
 *
 */
public final class ClusterGroupManager {

    private static final Logger LOG = LoggerFactory.getLogger(ClusterGroupManager.class);

    private final long locks;
    private final List<ClusterGroup> groups;
    private ClusterGroupLocker locker;
    private String server;
    private String subject;

    public ClusterGroupManager(long locks) {
        this.locks = locks;
        this.groups = new ArrayList<ClusterGroup>();
        this.subject = "";
        this.server = "";
    }

    public void init(String server, ClusterGroupLocker locker) {
        Tools.requireNonNull(server, "server");
        Tools.requireNonNull(locker, "locker");

        this.server = server;
        this.locker = locker;
    }

    public ClusterGroupManager add(ClusterGroup group) {
        Tools.requireNonNull(group, "group");

        LOG.info("add subject:{}", group.name());

        if (StringKit.isEmpty(group.name()) == false) {
            groups.add(group);
        }

        return this;
    }

    /**
     * 一次调度 tick：准备校验 → 抢占/接管 group → 续约或失锁释放 → 空闲检查。
     */
    public void tick() {
        prepare();
        findWork();
        keepAlive();
        checkIdle();
    }

    private void prepare() {
        if (StringKit.isEmpty(server)) {
            throw new RuntimeException("server invalid");
        }

        if (locker == null) {
            throw new RuntimeException("locker invalid");
        }
    }

    private void findWork() {
        if (StringKit.isEmpty(subject) == false) {
            return;
        }

        if (CollectionKit.isEmpty(groups)) {
            LOG.warn("groups empty");
            return;
        }

        for (ClusterGroup group : groups) {
            String candidate = group.name();
            if (locker.lock(candidate, server, locks)) {
                // 只启动一次
                gotThenStart(group);
                break;
            }

            // 抢占失败但租约仍是本节点 id：同节点重启后 Redis 未过期的遗留租约，直接接管并续约，避免等 TTL 过期
            if (Tools.equals(locker.owner(candidate), server)) {
                LOG.info("reuse owned subject:{}, server:{}", candidate, server);
                gotThenStart(group);
                locker.expireAt(candidate, System.currentTimeMillis() + locks);
                break;
            }
        }
    }

    private void gotThenStart(ClusterGroup group) {
        subject = group.name();
        LOG.info("gotAndStart subject:{}, server:{}", subject, server);
        group.start();
    }

    private void keepAlive() {
        String current = subject;
        if (StringKit.isEmpty(current)) {
            LOG.debug("server:{} keepAlive end, subject empty", server);
            return;
        }

        String owner = locker.owner(current);
        if (Tools.equals(owner, server)) {
            LOG.info("server:{} keepAlive success:{}, subject:{}", server, true, current);
            locker.expireAt(current, System.currentTimeMillis() + locks);
            return;
        }

        if (StringKit.isEmpty(owner)) {
            // key 恰好过期（Redis 重启/过期/续约静默失败且未被其他节点拿走）：当场原子占回，不停止 works
            if (locker.lock(current, server, locks)) {
                LOG.warn("server:{} keepAlive reacquire expired subject:{}", server, current);
                return;
            }
            // 占回失败说明检查与抢锁之间已被其他节点抢走
            owner = locker.owner(current);
        }

        // 已被其他节点持有：停止本地 works、清空 subject，下一轮 tick 自由竞争
        LOG.warn("server:{} lost subject:{}, owner:{}, stop local works", server, current, owner);
        release(current);
    }

    private void checkIdle() {
        if (CollectionKit.isEmpty(groups)) {
            return;
        }

        for (ClusterGroup group : groups) {
            if (StringKit.isEmpty(locker.owner(group.name()))) {
                LOG.warn("server:{} checkIdle subject:{} no worker", server, group.name());
            }
        }
    }

    /**
     * 停止本地 group 的 works 并清空 subject。
     *
     * @param current 当前持有的 subject
     */
    void release(String current) {
        subject = "";
        for (ClusterGroup group : groups) {
            if (current.equals(group.name()) == false) {
                continue;
            }
            try {
                group.stop();
            } catch (Exception e) {
                LOG.error("stop group error, subject:{}", current, e);
            }
        }
    }

    /**
     * 当前持有的 group 主题；未持有时为空串（测试/观测用）。
     *
     * @return 当前 subject
     */
    String currentSubject() {
        return subject;
    }

    public boolean isEmpty() {
        return groups.isEmpty();
    }
}
