/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev). All rights reserved.
 *
 * This file is part of Panova and is licensed under the Panova Source License, Version 1.0.
 * Free for personal, non-commercial study and internal, non-production evaluation only.
 * Commercial use, production deployment, and customer delivery require prior authorization.
 *
 * Provided "AS IS", without warranty of any kind.
 * See the LICENSE file in the repository root for full terms and authorization requests.
 */

package cn.zclabs.panova.infrastructure.cache;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/**
 * Redis 发布订阅：多实例之间转发轻量通知，例如“某用户有新消息”
 * <p>
 * 发布不保证送达；订阅方断线期间的通知会丢失，调用方须在重连后重新查询，或通过定时查询补齐遗漏的变化
 * 第一次订阅时才启动监听容器，没有订阅的实例不占用 Redis 订阅连接；应用关闭时停止
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-25
 */
@Slf4j
@Component
public class RedisTopicManager {

    /**
     * 本实例的订阅容器
     */
    private final RedisMessageListenerContainer container;

    /**
     * 发布通知用的模板
     */
    private final StringRedisTemplate redisTemplate;

    /**
     * 监听容器是否已经启动
     */
    private boolean started;

    /**
     * 创建发布订阅组件
     *
     * @param redisTemplate     发布通知用的模板
     * @param connectionFactory Redis 连接
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public RedisTopicManager(StringRedisTemplate redisTemplate, RedisConnectionFactory connectionFactory) {
        this.redisTemplate = redisTemplate;
        this.container = new RedisMessageListenerContainer();
        this.container.setConnectionFactory(connectionFactory);
    }

    /**
     * 向频道发布一条文本通知
     *
     * @param topic   频道名
     * @param message 通知内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public void publish(String topic, String message) {
        redisTemplate.convertAndSend(topic, message);
    }

    /**
     * 订阅频道；处理异常只记录日志，不影响同一频道的后续通知
     *
     * @param topic   频道名
     * @param handler 收到通知后的处理，参数为通知内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    public void subscribe(String topic, Consumer<String> handler) {
        container.addMessageListener((message, _) -> {
            try {
                handler.accept(new String(message.getBody(), StandardCharsets.UTF_8));
            } catch (RuntimeException ex) {
                log.warn("Redis 频道通知处理失败, topic={}", topic, ex);
            }
        }, new ChannelTopic(topic));
        startIfNeeded();
    }

    /**
     * 应用关闭时停止监听容器
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    @PreDestroy
    public synchronized void shutdown() {
        if (!started) {
            return;
        }
        try {
            container.destroy();
        } catch (Exception ex) {
            log.warn("关闭 Redis 订阅容器失败", ex);
        }
    }

    /**
     * 第一次订阅时启动监听容器
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    private synchronized void startIfNeeded() {
        if (started) {
            return;
        }
        container.afterPropertiesSet();
        container.start();
        started = true;
    }
}
