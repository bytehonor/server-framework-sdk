package com.bytehonor.sdk.framework.server.scheduler.work;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.bytehonor.sdk.framework.lang.core.CollectionKit;
import com.bytehonor.sdk.framework.lang.core.StringKit;
import com.bytehonor.sdk.framework.lang.core.Tools;
import com.bytehonor.sdk.framework.server.scheduler.work.lock.SpringWorkLocker;

/**
 * 集群模式，一个server独占一个group
 * 
 * @author lijianqiang
 *
 */
public final class ClusterGroupFactory {

    private static final Logger LOG = LoggerFactory.getLogger(ClusterGroupFactory.class);

    private final long locks;
    private final List<ClusterGroup> groups;
    private SpringWorkLocker locker;
    private String server;
    private String subject;

    public ClusterGroupFactory(long locks) {
        this.locks = locks;
        this.groups = new ArrayList<ClusterGroup>();
        this.subject = "";
        this.server = "";
    }

    public void init(String server, SpringWorkLocker locker) {
        Tools.requireNonNull(server, "server");
        Tools.requireNonNull(locker, "locker");

        this.server = server;
        this.locker = locker;
    }

    public ClusterGroupFactory add(ClusterGroup group) {
        Tools.requireNonNull(group, "group");

        LOG.info("add subject:{}", group.subject());

        if (StringKit.isEmpty(group.subject()) == false) {
            groups.add(group);
        }

        return this;
    }

    public void play() {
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
            if (locker.lock(group.subject(), server, locks) == false) {
                continue;
            }

            // 只启动一次
            gotThenStart(group);
            break;
        }
    }

    private void gotThenStart(ClusterGroup group) {
        subject = group.subject();
        LOG.info("gotAndStart subject:{}, server:{}", subject, server);
        group.start();
    }

    private void keepAlive() {
        if (StringKit.isEmpty(subject)) {
            LOG.debug("server:{} keepAlive end, subject empty", server);
            return;
        }

        String which = locker.which(subject);
        boolean success = Tools.equals(which, server);
        LOG.info("server:{} keepAlive success:{}, subject:{}", server, success, subject);
        if (success) {
            locker.expireAt(subject, System.currentTimeMillis() + locks);
        }
    }

    private void checkIdle() {
        if (CollectionKit.isEmpty(groups)) {
            return;
        }

        for (ClusterGroup group : groups) {
            if (StringKit.isEmpty(locker.which(group.subject()))) {
                LOG.warn("server:{} checkIdle subject:{} no worker", server, group.subject());
            }
        }
    }

    public boolean isEmpty() {
        return groups.isEmpty();
    }
}
