package com.bytehonor.sdk.framework.server.thread;

import java.util.Objects;
import java.util.concurrent.LinkedBlockingQueue;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 阻塞队列消费线程：一次消费一条，队列空时阻塞等待。
 * <p>
 * 与 {@code lang} 0.6.7 移除的同名类保持相同语义（队列容量、单线程、逐条消费），
 * 目的是让还停留在「阻塞队列 + 消费线程」模型的业务方不需要改写并发逻辑即可升级 SDK。
 * 若后续要统一到 {@code ScheduleTaskPoolExecutor} 这类定时轮询模型，可直接替换实现，调用方不受影响。
 * </p>
 * <p>
 * 消费线程为守护线程，JVM 退出时不阻塞；队列满时 {@link #add(Object)} 直接抛
 * {@link IllegalStateException}，不做静默丢弃——丢弃会让业务以为消息已处理。
 * </p>
 *
 * @author lijianqiang
 *
 * @param <T> 消息类型
 */
public class LinkedBlockingThread<T> {

    private static final Logger LOG = LoggerFactory.getLogger(LinkedBlockingThread.class);

    private static final int QUEUE_SIZE = 4096;

    private final LinkedBlockingQueue<T> queue;

    private final Thread thread;

    private LinkedBlockingThread(int queues, QueueConsumer<T> consumer) {
        this.queue = new LinkedBlockingQueue<T>(queues);
        this.thread = new Thread(() -> loop(consumer), "LinkedBlockingThread-" + System.nanoTime());
        this.thread.setDaemon(true);
    }

    private void loop(QueueConsumer<T> consumer) {
        while (true) {
            T payload;
            try {
                payload = this.queue.take();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                LOG.warn("interrupted, queue size:{}", this.queue.size());
                return;
            }

            try {
                consumer.consume(payload);
            } catch (Exception e) {
                LOG.error("consume failed, payload:{}", payload, e);
            }
        }
    }

    /**
     * 按默认队列容量创建。
     *
     * @param consumer 消费回调
     * @param <T> 消息类型
     * @return 消费线程
     */
    public static <T> LinkedBlockingThread<T> create(QueueConsumer<T> consumer) {
        return create(QUEUE_SIZE, consumer);
    }

    /**
     * 按指定队列容量创建。
     *
     * @param queues 队列容量
     * @param consumer 消费回调
     * @param <T> 消息类型
     * @return 消费线程
     */
    public static <T> LinkedBlockingThread<T> create(int queues, QueueConsumer<T> consumer) {
        Objects.requireNonNull(consumer, "consumer");
        if (queues <= 0) {
            throw new IllegalArgumentException("queues must be positive");
        }
        return new LinkedBlockingThread<T>(queues, consumer);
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
        LOG.info("[{}] start", thread.getName());
    }

    /**
     * 投递一条消息；队列满时抛 {@link IllegalStateException}。
     *
     * @param payload 消息
     */
    public void add(T payload) {
        if (payload == null) {
            LOG.warn("add payload null");
            return;
        }
        if (this.queue.offer(payload) == false) {
            throw new IllegalStateException("queue is full, size:" + this.queue.size());
        }
    }

    /**
     * 设置线程名，便于线上排查。
     *
     * @param name 线程名
     * @return 当前对象
     */
    public LinkedBlockingThread<T> name(String name) {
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
    public LinkedBlockingThread<T> mount(Class<?> parent) {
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
