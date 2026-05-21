package com.cosxai.legalcase.config.mq;

import com.cosxai.core.common.queue.QueueMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RBlockingQueue;
import org.redisson.api.RedissonClient;
import org.redisson.api.listener.MessageListener;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for RedissonMQ Tests the Redisson-based message queue implementation with
 * listener support
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RedissonMQ Tests")
class RedissonMQTest {

    @Mock
    private RedissonClient redissonClient;

    @Mock
    private RBlockingQueue<QueueMessage> mockQueue;

    @InjectMocks
    private RedissonMQ redissonMQ;

    private static final String QUEUE_NAME = "test-queue";

    private static final int LISTENER_ID = 123;

    @BeforeEach
    void setUp() {
        when(redissonClient.<QueueMessage>getBlockingQueue(anyString())).thenReturn(mockQueue);
    }

    @Nested
    @DisplayName("Send Message Tests")
    class SendMessageTests {

        @Test
        @DisplayName("Should send message with generated metadata")
        void send_shouldAddMetadataAndSend() {
            // Given
            TestMessage message = new TestMessage("test-content");

            ArgumentCaptor<TestMessage> messageCaptor = ArgumentCaptor.forClass(TestMessage.class);
            when(mockQueue.offer(messageCaptor.capture())).thenReturn(true);

            // When
            redissonMQ.send(QUEUE_NAME, message);

            // Then
            verify(redissonClient).getBlockingQueue(QUEUE_NAME);
            verify(mockQueue).offer(any(TestMessage.class));

            TestMessage capturedMessage = messageCaptor.getValue();
            assertThat(capturedMessage.getMsgId()).isNotNull();
            assertThat(capturedMessage.getTimestamp()).isGreaterThan(0);
            assertThat(capturedMessage.content).isEqualTo("test-content");
        }

        @Test
        @DisplayName("Should use same queue for send and subscribe")
        void send_shouldUseBlockingQueue() {
            // Given
            TestMessage message = new TestMessage("content");

            // When
            redissonMQ.send(QUEUE_NAME, message);

            // Then
            verify(redissonClient).getBlockingQueue(QUEUE_NAME);
            verify(mockQueue).offer(any(TestMessage.class));
        }

    }

    @Nested
    @DisplayName("Subscribe Tests")
    class SubscribeTests {

        @Test
        @DisplayName("Should subscribe listener to queue")
        void subscribe_shouldRegisterListener() {
            // Given
            @SuppressWarnings("unchecked")
            MessageListener<QueueMessage> listener = mock(MessageListener.class);
            when(mockQueue.subscribeOnElements(any(Consumer.class))).thenReturn(LISTENER_ID);

            // When
            redissonMQ.subscribe(QUEUE_NAME, listener);

            // Then
            verify(redissonClient).getBlockingQueue(QUEUE_NAME);
            verify(mockQueue).subscribeOnElements(any(Consumer.class));
        }

        @Test
        @DisplayName("Should invoke listener when message received")
        void subscribe_shouldInvokeListenerOnMessage() throws InterruptedException {
            // Given
            CountDownLatch latch = new CountDownLatch(1);
            AtomicReference<Consumer<QueueMessage>> capturedConsumer = new AtomicReference<>();
            when(mockQueue.subscribeOnElements(any(Consumer.class))).thenAnswer(invocation -> {
                capturedConsumer.set(invocation.getArgument(0));
                return LISTENER_ID;
            });

            @SuppressWarnings("unchecked")
            MessageListener<QueueMessage> listener = mock(MessageListener.class);
            doAnswer(inv -> {
                latch.countDown();
                return null;
            }).when(listener).onMessage(anyString(), any());

            TestMessage message = new TestMessage("test-content");
            message.setMsgId("msg-123");

            // When
            redissonMQ.subscribe(QUEUE_NAME, listener);

            // Simulate message arrival (now dispatched to virtual thread)
            Consumer<QueueMessage> consumer = capturedConsumer.get();
            assertThat(consumer).isNotNull();
            consumer.accept(message);

            // Wait for async execution
            assertThat(latch.await(2, TimeUnit.SECONDS)).isTrue();

            // Then
            verify(listener).onMessage(eq(QUEUE_NAME), eq(message));
        }

        @Test
        @DisplayName("Should handle listener exception gracefully")
        void subscribe_shouldHandleListenerException() throws InterruptedException {
            // Given
            CountDownLatch latch = new CountDownLatch(1);
            AtomicReference<Consumer<QueueMessage>> capturedConsumer = new AtomicReference<>();
            when(mockQueue.subscribeOnElements(any(Consumer.class))).thenAnswer(invocation -> {
                capturedConsumer.set(invocation.getArgument(0));
                return LISTENER_ID;
            });

            @SuppressWarnings("unchecked")
            MessageListener<QueueMessage> listener = mock(MessageListener.class);
            doAnswer(inv -> {
                latch.countDown();
                throw new RuntimeException("Listener error");
            }).when(listener).onMessage(anyString(), any());

            TestMessage message = new TestMessage("test");

            // When
            redissonMQ.subscribe(QUEUE_NAME, listener);
            Consumer<QueueMessage> consumer = capturedConsumer.get();

            // Then - Should not throw exception (error is caught inside the virtual
            // thread)
            assertThatCode(() -> consumer.accept(message)).doesNotThrowAnyException();

            // Wait for async execution
            assertThat(latch.await(2, TimeUnit.SECONDS)).isTrue();

            verify(listener).onMessage(QUEUE_NAME, message);
        }

        @Test
        @DisplayName("Should store listener ID for later unsubscribe")
        void subscribe_shouldStoreListenerId() {
            // Given
            @SuppressWarnings("unchecked")
            MessageListener<QueueMessage> listener = mock(MessageListener.class);
            when(mockQueue.subscribeOnElements(any(Consumer.class))).thenReturn(LISTENER_ID);

            // When
            redissonMQ.subscribe(QUEUE_NAME, listener);

            // Then
            // The listener ID should be stored internally
            // This will be verified in the shutdown test
            verify(mockQueue).subscribeOnElements(any(Consumer.class));
        }

        @Test
        @DisplayName("Should support multiple listeners on different queues")
        void subscribe_shouldSupportMultipleQueues() {
            // Given
            String queue1 = "queue-1";
            String queue2 = "queue-2";

            @SuppressWarnings("unchecked")
            RBlockingQueue<QueueMessage> mockQueue1 = mock(RBlockingQueue.class);
            @SuppressWarnings("unchecked")
            RBlockingQueue<QueueMessage> mockQueue2 = mock(RBlockingQueue.class);

            when(redissonClient.<QueueMessage>getBlockingQueue(queue1)).thenReturn(mockQueue1);
            when(redissonClient.<QueueMessage>getBlockingQueue(queue2)).thenReturn(mockQueue2);
            when(mockQueue1.subscribeOnElements(any())).thenReturn(101);
            when(mockQueue2.subscribeOnElements(any())).thenReturn(102);

            @SuppressWarnings("unchecked")
            MessageListener<QueueMessage> listener1 = mock(MessageListener.class);
            @SuppressWarnings("unchecked")
            MessageListener<QueueMessage> listener2 = mock(MessageListener.class);

            // When
            redissonMQ.subscribe(queue1, listener1);
            redissonMQ.subscribe(queue2, listener2);

            // Then
            verify(mockQueue1).subscribeOnElements(any(Consumer.class));
            verify(mockQueue2).subscribeOnElements(any(Consumer.class));
        }

    }

    @Nested
    @DisplayName("Polling Tests")
    class PollingTests {

        @Test
        @DisplayName("Should poll messages from queue")
        void getMessages_shouldPollFromQueue() {
            // Given
            TestMessage msg1 = new TestMessage("msg-1");
            TestMessage msg2 = new TestMessage("msg-2");
            List<QueueMessage> messages = Arrays.asList(msg1, msg2);

            when(mockQueue.poll(2)).thenReturn((List) messages);

            // When
            List<TestMessage> result = redissonMQ.getMessages(QUEUE_NAME, 2, TestMessage.class);

            // Then
            verify(redissonClient).getBlockingQueue(QUEUE_NAME);
            verify(mockQueue).poll(2);
            assertThat(result).hasSize(2);
            assertThat(result.get(0)).isInstanceOf(TestMessage.class);
            assertThat(((TestMessage) result.get(0)).getContent()).isEqualTo("msg-1");
        }

        @Test
        @DisplayName("Should handle empty queue")
        void getMessages_shouldHandleEmptyQueue() {
            // Given
            when(mockQueue.poll(5)).thenReturn(null);

            // When
            List<TestMessage> result = redissonMQ.getMessages(QUEUE_NAME, 5, TestMessage.class);

            // Then
            verify(mockQueue).poll(5);
            assertThat(result).isNull();
        }

    }

    @Nested
    @DisplayName("Shutdown Tests")
    class ShutdownTests {

        @Test
        @DisplayName("Should unsubscribe all listeners on shutdown")
        void shutdown_shouldUnsubscribeAllListeners() {
            // Given
            String queue1 = "queue-1";
            String queue2 = "queue-2";

            @SuppressWarnings("unchecked")
            RBlockingQueue<QueueMessage> mockQueue1 = mock(RBlockingQueue.class);
            @SuppressWarnings("unchecked")
            RBlockingQueue<QueueMessage> mockQueue2 = mock(RBlockingQueue.class);

            when(redissonClient.<QueueMessage>getBlockingQueue(queue1)).thenReturn(mockQueue1);
            when(redissonClient.<QueueMessage>getBlockingQueue(queue2)).thenReturn(mockQueue2);
            when(mockQueue1.subscribeOnElements(any())).thenReturn(101);
            when(mockQueue2.subscribeOnElements(any())).thenReturn(102);

            @SuppressWarnings("unchecked")
            MessageListener<QueueMessage> listener1 = mock(MessageListener.class);
            @SuppressWarnings("unchecked")
            MessageListener<QueueMessage> listener2 = mock(MessageListener.class);

            // Subscribe to multiple queues
            redissonMQ.subscribe(queue1, listener1);
            redissonMQ.subscribe(queue2, listener2);

            // When
            redissonMQ.shutdown();

            // Then
            verify(mockQueue1).unsubscribe(101);
            verify(mockQueue2).unsubscribe(102);
            verify(redissonClient).shutdown();
        }

        @Test
        @DisplayName("Should handle unsubscribe errors gracefully")
        void shutdown_shouldHandleUnsubscribeErrors() {
            // Given
            @SuppressWarnings("unchecked")
            MessageListener<QueueMessage> listener = mock(MessageListener.class);
            when(mockQueue.subscribeOnElements(any())).thenReturn(LISTENER_ID);
            doThrow(new RuntimeException("Unsubscribe error")).when(mockQueue).unsubscribe(LISTENER_ID);

            redissonMQ.subscribe(QUEUE_NAME, listener);

            // When & Then - Should not throw exception
            assertThatCode(() -> redissonMQ.shutdown()).doesNotThrowAnyException();

            verify(mockQueue).unsubscribe(LISTENER_ID);
            verify(redissonClient).shutdown();
        }

        @Test
        @DisplayName("Should clear listener map after shutdown")
        void shutdown_shouldClearListenerMap() {
            // Given
            @SuppressWarnings("unchecked")
            MessageListener<QueueMessage> listener = mock(MessageListener.class);
            when(mockQueue.subscribeOnElements(any())).thenReturn(LISTENER_ID);

            redissonMQ.subscribe(QUEUE_NAME, listener);

            // When
            redissonMQ.shutdown();

            // Then
            verify(mockQueue).unsubscribe(LISTENER_ID);

            // If we try to shutdown again, it should not attempt to unsubscribe
            reset(mockQueue, redissonClient);
            redissonMQ.shutdown();
            verify(mockQueue, never()).unsubscribe(anyInt());
            verify(redissonClient).shutdown();
        }

    }

    @Nested
    @DisplayName("Integration-like Tests")
    class IntegrationTests {

        @Test
        @DisplayName("Should handle complete message flow")
        void completeFlow_shouldSendAndReceiveMessage() throws InterruptedException {
            // Given
            CountDownLatch latch = new CountDownLatch(1);
            AtomicReference<QueueMessage> receivedMessage = new AtomicReference<>();
            AtomicReference<Consumer<QueueMessage>> capturedConsumer = new AtomicReference<>();

            when(mockQueue.subscribeOnElements(any(Consumer.class))).thenAnswer(invocation -> {
                capturedConsumer.set(invocation.getArgument(0));
                return LISTENER_ID;
            });

            MessageListener<QueueMessage> listener = (channel, msg) -> {
                receivedMessage.set(msg);
                latch.countDown();
            };

            TestMessage originalMessage = new TestMessage("integration-test");

            // When
            // Subscribe first
            redissonMQ.subscribe(QUEUE_NAME, listener);

            // Send message
            redissonMQ.send(QUEUE_NAME, originalMessage);

            // Simulate message processing
            Consumer<QueueMessage> consumer = capturedConsumer.get();
            consumer.accept(originalMessage);

            // Then
            boolean received = latch.await(1, TimeUnit.SECONDS);
            assertThat(received).isTrue();
            assertThat(receivedMessage.get()).isNotNull();
            assertThat(((TestMessage) receivedMessage.get()).content).isEqualTo("integration-test");
        }

    }

    // Test helper class
    static class TestMessage extends QueueMessage {

        private String content;

        public TestMessage(String content) {
            this.content = content;
        }

        public String getContent() {
            return content;
        }

        public void setContent(String content) {
            this.content = content;
        }

    }

}