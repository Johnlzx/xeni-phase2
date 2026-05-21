package com.cosxai.legalcase.config.mq;

import com.alibaba.ttl.threadpool.TtlExecutors;
import com.cosxai.core.common.queue.QueueInterface;
import com.cosxai.core.common.queue.QueueMessage;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBlockingQueue;
import org.redisson.api.RedissonClient;
import org.redisson.api.listener.MessageListener;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

@Slf4j
@Component
public class RedissonMQ implements QueueInterface {

    private final RedissonClient redissonClient;

    private final Map<String, Integer> listenerIds = new ConcurrentHashMap<>();

    /**
     * Dedicated executor for message listener callbacks. Redisson's subscribeOnElements()
     * runs callbacks on Netty event-loop threads where synchronous Redisson operations
     * (queue.offer, lock.tryLock) are forbidden. Offloading to this executor avoids
     * IllegalStateException.
     */
    private final ExecutorService listenerExecutor = TtlExecutors
        .getTtlExecutorService(Executors.newVirtualThreadPerTaskExecutor());

    public RedissonMQ(RedissonClient redissonClient) {
        this.redissonClient = redissonClient;
    }

    @Override
    public <T extends QueueMessage> void send(String queueName, T message) {
        message.setMsgId(UUID.randomUUID().toString());
        message.setTimestamp(System.currentTimeMillis());

        RBlockingQueue<T> queue = redissonClient.getBlockingQueue(queueName);
        queue.offer(message);

        log.debug("Message sent to queue: {}", queueName);
    }

    @Override
    public void subscribe(String queueName, MessageListener listener) {
        RBlockingQueue<QueueMessage> queue = redissonClient.getBlockingQueue(queueName);

        // Offload listener callback from Netty event-loop thread to a virtual thread
        // so that synchronous Redisson calls inside listeners work correctly.
        Consumer<QueueMessage> consumer = message -> {
            listenerExecutor.execute(() -> {
                try {
                    listener.onMessage(queueName, message);
                }
                catch (Exception e) {
                    log.error("Error processing message from queue {}: {}", queueName, e.getMessage(), e);
                }
            });
        };

        int listenerId = queue.subscribeOnElements(consumer);
        listenerIds.put(queueName, listenerId);

        log.info("Subscribed listener to queue: {} with listener ID: {}", queueName, listenerId);
    }

    @PreDestroy
    @Override
    public void shutdown() {
        listenerIds.forEach((queueName, listenerId) -> {
            try {
                RBlockingQueue<?> queue = redissonClient.getBlockingQueue(queueName);
                queue.unsubscribe(listenerId);
                log.info("Unsubscribed listener from queue: {}, listener ID: {}", queueName, listenerId);
            }
            catch (Exception e) {
                log.warn("Error unsubscribing listener from queue {}: {}", queueName, e.getMessage());
            }
        });
        listenerIds.clear();

        listenerExecutor.shutdown();
        redissonClient.shutdown();
    }

    @Override
    public <T extends QueueMessage> List<T> getMessages(String queueName, int batchSize, Class<T> clazz) {
        RBlockingQueue<T> queue = redissonClient.getBlockingQueue(queueName);
        return queue.poll(batchSize);
    }

}