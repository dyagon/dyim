package com.dyim.consumer;

import org.apache.rocketmq.client.apis.ClientConfiguration;
import org.apache.rocketmq.client.apis.ClientServiceProvider;
import org.apache.rocketmq.client.apis.consumer.ConsumeResult;
import org.apache.rocketmq.client.apis.consumer.FilterExpression;
import org.apache.rocketmq.client.apis.consumer.FilterExpressionType;
import org.apache.rocketmq.client.apis.consumer.PushConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

/**
 * 调试用：订阅 dyim_chat，打印消息 ID 和内容。
 */
@Component
public class ChatMessageConsumer implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(ChatMessageConsumer.class);
    private static final String TOPIC = "dyim_chat";
    private static final String CONSUMER_GROUP = "dyim_debug_consumer";

    @Value("${rocketmq.endpoints:localhost:8081}")
    private String endpoints;

    private PushConsumer consumer;
    private volatile boolean running;

    @Override
    public void start() {
        try {
            ClientConfiguration config = ClientConfiguration.newBuilder()
                    .setEndpoints(endpoints)
                    .build();
            ClientServiceProvider provider = ClientServiceProvider.loadService();
            FilterExpression filter = new FilterExpression("*", FilterExpressionType.TAG);
            consumer = provider.newPushConsumerBuilder()
                    .setClientConfiguration(config)
                    .setConsumerGroup(CONSUMER_GROUP)
                    .setSubscriptionExpressions(Collections.singletonMap(TOPIC, filter))
                    .setMessageListener(messageView -> {
                        ByteBuffer buf = messageView.getBody();
                        byte[] bytes = new byte[buf.remaining()];
                        buf.get(bytes);
                        String body = new String(bytes, StandardCharsets.UTF_8);
                        String msgId = messageView.getMessageId().toString();
                        String keys = messageView.getKeys().stream().findFirst().orElse("");
                        log.info("[DEBUG] msgId={} messageId={} body={}", keys, msgId, body);
                        return ConsumeResult.SUCCESS;
                    })
                    .build();
            log.info("ChatMessageConsumer started, topic={}", TOPIC);
        } catch (Throwable e) {
            log.error("ChatMessageConsumer start failed", e);
            throw new RuntimeException(e);
        }
        running = true;
    }

    @Override
    public void stop() {
        running = false;
        if (consumer != null) {
            try {
                consumer.close();
            } catch (Throwable ignored) {}
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}
