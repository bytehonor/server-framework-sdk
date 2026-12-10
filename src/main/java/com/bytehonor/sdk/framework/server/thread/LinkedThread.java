package com.bytehonor.sdk.framework.server.thread;

import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedQueue;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 无界队列轮询线程：一次取一条消费，队列空时休眠固定间隔再取。
 * <p>
 * 与 {@link LinkedBlockingThread} 的差别：本类不阻塞等待、队列无上限，代价是空队列时有最长
 * {@link #INTERVAL_MILLIS} 毫秒的取数延迟；适合「抓取请求」这类允许秒级延迟、但不能因队列满而失败的场景。
 * </p>
 * <p>
 * 语义与 {@code lang} 0.6.7 移除的同名类一致，用于让沿用旧模型的业务方平滑升级。
 * </p>
 *
 * @author lijianqiang
 *
 * @param <T> 消息类型
 */
public class LinkedThread<T> {

    private static final Logger LOG = LoggerFactory.getLogger(LinkedThread.class);

    private static final long INTERVAL_MILLIS = 1000L;

    private final ConcurrentLinkedQueue<T> queue;

    private final Thread thread;

    private final long intervals;

    private LinkedThread(QueueConsumer<T> consumer, long intervals) {
        this.queue = new ConcurrentLinkedQueue<T>();
        this.intervals = intervals;
        this.thread = new Thread(() -> loop(consumer), "LinkedThread-" + System.nanoTime());
        this.thread.setDaemon(true);
    }

    private void loop(QueueConsumer<T> consumer) {
        while (true) {
            T payload = this.queue.poll();
            if (payload == null) {
                try {
                    Thread.sleep(this.intervals);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    LOG.warn("interrupted, queue size:{}", this.queue.size());
                    return;
                }
                continue;
            }

            try {
                consumer.consume(payload);
            } catch (Exception e) {
                LOG.error("consume failed, payload:{}", payload, e);
            }
        }
    }

    /**
     * @param consumer 消费回调
     * @param <T> 消息类型
     * @return 轮询线程
     */
    public static <T> LinkedThread<T> create(QueueConsumer<T> consumer) {
        return create(consumer, INTERVAL_MILLIS);
    }

    /**
     * @param consumer 消费回调
     * @param intervals 空队列时的休眠间隔，毫秒
     * @param <T> 消息类型
     * @return 轮询线程
     */
    public static <T> LinkedThread<T> create(QueueConsumer<T> consumer, long intervals) {
        Objects.requireNonNull(consumer, "consumer");
        if (intervals <= 0) {
            throw new IllegalArgumentException("intervals must be positive");
        }
        return new LinkedThread<T>(consumer, intervals);
    }

    /**
     * 启动消费线程。
     */
    public void start() {
        if (this.thread.isAlive()) {
            LOG.warn("[{}] already started", thread.getName());
            return;
        }
        this.thread.start();
        LOG.info("[{}] start, intervals:{}", thread.getName(), this.intervals);
    }

    /**
     * 投递一条消息；队列无上限，不会失败。
     *
     * @param payload 消息
     */
    public void add(T payload) {
        if (payload == null) {
            LOG.warn("add payload null");
            return;
        }
        this.queue.add(payload);
    }

    /**
     * 设置线程名。
     *
     * @param name 线程名
     * @return 当前对象
     */
    public LinkedThread<T> name(String name) {
        Objects.requireNonNull(name, "name");
        this.thread.setName(name);
        return this;
    }

    /**
     * 以挂载类的简名作为线程名。
     *
     * @param parent 挂载类
     * @return 当前对象
     */
    public LinkedThread<T> mount(Class<?> parent) {
        Objects.requireNonNull(parent, "parent");
        return name(parent.getSimpleName());
    }

    /**
     * 当前排队中的消息数。
     *
     * @return 队列长度
     */
    public int size() {
        return this.queue.size();
    }
}
