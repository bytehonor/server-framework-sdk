package com.bytehonor.sdk.framework.server.thread;

/**
 * 队列消费回调：由 {@link LinkedBlockingThread} 在独立线程上逐个调用。
 *
 * @author lijianqiang
 *
 * @param <T> 消息类型
 */
public interface QueueConsumer<T> {

    /**
     * 消费一条消息。实现方不应抛出受检异常；运行时异常由消费线程记录日志后继续下一条。
     *
     * @param payload 消息
     */
    public void consume(T payload);
}
