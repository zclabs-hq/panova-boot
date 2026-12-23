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

package cn.zclabs.panova.modules.system.infrastructure.message;

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.cache.RedisTopicManager;
import cn.zclabs.panova.infrastructure.security.session.SessionContextCache;
import cn.zclabs.panova.modules.system.domain.enums.MessageInboxKind;
import cn.zclabs.panova.modules.system.domain.event.MessageInboxChangedEvent;
import cn.zclabs.panova.modules.system.domain.event.SysTaskChangedEvent;
import cn.zclabs.panova.modules.system.domain.event.TenantSwitchedEvent;
import jakarta.annotation.PreDestroy;
import lombok.Builder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.stream.Collectors;

/**
 * 通过 SSE 和 Redis 转发收件箱与任务变化，断连后由前端补查
 * 连接绑定用户、工作区和令牌，令牌失效或切换租户时关闭，最长保持 30 分钟
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
@Slf4j
@Component
public class MessageInboxPushManager {

    /**
     * 多实例转发提示的 Redis 频道
     */
    private static final String TOPIC = "panova:message:inbox";

    /**
     * 连接最长保持时间，到期后由心跳正常关闭，前端自动重连并补查一次
     */
    private static final Duration CONNECTION_TIMEOUT = Duration.ofMinutes(30);

    /**
     * 心跳间隔，短于常见代理的空闲断开时间
     */
    private static final Duration HEARTBEAT_INTERVAL = Duration.ofSeconds(25);

    /**
     * 连接的异步超时，比最长保持时间多留两次心跳；到期由心跳正常关闭，只有心跳停摆时才由容器按超时结束
     * 按超时结束的请求在接口日志中记为失败，不作为正常到期处理
     */
    private static final Duration EMITTER_TIMEOUT = CONNECTION_TIMEOUT.plus(HEARTBEAT_INTERVAL.multipliedBy(2));

    /**
     * 同一用户在本实例的连接上限，达到上限后拒绝新连接
     */
    private static final int MAX_CONNECTIONS_PER_USER = 10;

    /**
     * 建立连接时的补查事件名，前端据此刷新两个页签
     */
    private static final String INBOX_EVENT = "inbox";

    /**
     * 后台任务变化的事件名，数据为任务的状态和计数
     */
    private static final String TASK_EVENT = "task";

    /**
     * 涉及待办类站内信时的事件数据
     */
    private static final String TODO_DATA = "todo";

    /**
     * 多实例转发
     */
    private final RedisTopicManager redisTopicManager;

    /**
     * 读取令牌当前绑定的工作区
     */
    private final SessionContextCache sessionContextCache;

    /**
     * 心跳调度器
     */
    private final ThreadPoolTaskScheduler messagePushScheduler;

    /**
     * 本实例的连接，键为连接 ID
     */
    private final Map<String, Connection> connections = new ConcurrentHashMap<>();

    /**
     * 心跳任务，第一次建立连接时启动，应用关闭时取消
     */
    private ScheduledFuture<?> heartbeat;

    /**
     * 注入转发、会话缓存和心跳调度器
     *
     * @param redisTopicManager    多实例转发
     * @param sessionContextCache  会话缓存
     * @param messagePushScheduler 心跳调度器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public MessageInboxPushManager(RedisTopicManager redisTopicManager, SessionContextCache sessionContextCache,
                                   @Qualifier("messagePushScheduler") ThreadPoolTaskScheduler messagePushScheduler) {
        this.redisTopicManager = redisTopicManager;
        this.sessionContextCache = sessionContextCache;
        this.messagePushScheduler = messagePushScheduler;
    }

    /**
     * 为当前登录建立一条连接，连接建立后立即发送一次提示，前端据此补查断线期间的变化
     *
     * @param userId     用户 ID
     * @param tenantId   当前工作区，平台为空
     * @param tokenValue 当前登录令牌
     * @return {@link SseEmitter} 连接
     * @throws BizException 当前用户在本实例的连接数已达上限时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    public SseEmitter connect(Long userId, Long tenantId, String tokenValue) {
        // 1. 首次连接时启动 Redis 订阅和心跳任务
        startIfNeeded();
        Connection connection;

        // 2. 在同一把锁内检查数量并登记连接，避免并发连接突破上限
        synchronized (connections) {
            long count = connections.values().stream()
                .filter(current -> Objects.equals(current.userId(), userId))
                .count();
            if (count >= MAX_CONNECTIONS_PER_USER) {
                throw BizException.of(ResultCode.SSE_CONNECTION_LIMIT);
            }
            SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT.toMillis());
            connection = Connection.builder()
                .id(UuidUtils.uuid())
                .userId(userId)
                .tenantId(tenantId)
                .tokenValue(tokenValue)
                .connectedAt(Instant.now())
                .emitter(emitter)
                .build();
            emitter.onCompletion(() -> connections.remove(connection.id()));
            emitter.onTimeout(() -> close(connection));
            emitter.onError(_ -> connections.remove(connection.id()));
            connections.put(connection.id(), connection);
        }

        // 3. 在锁外发送初次提示，让前端重新查询断线期间的变化
        send(connection, INBOX_EVENT, INBOX_EVENT);
        return connection.emitter();
    }

    /**
     * 收件箱变化在事务提交后转发给所有实例；Redis 不可用时只提示本实例，其他实例上的客户端通过定时查询获取变化
     *
     * @param event 收件箱变化事件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @TransactionalEventListener(fallbackExecution = true)
    public void onInboxChanged(MessageInboxChangedEvent event) {
        broadcast(new InboxSignal(event.getTenantId(), event.getUserIds(), event.getKind(), event.isTodo(), null));
    }

    /**
     * 后台任务变化在事务提交后转发给所有实例，只推送给任务发起人；转发失败时与收件箱提示一样只提示本实例
     *
     * @param event 任务变化事件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @TransactionalEventListener(fallbackExecution = true)
    public void onTaskChanged(SysTaskChangedEvent event) {
        TaskSignal task = new TaskSignal(event.getTaskId().toString(), event.getStatus().name(), event.getTotal(),
            event.getSucceeded(), event.getFailed());
        broadcast(new InboxSignal(event.getTenantId(), Set.of(event.getUserId()), null, false, task));
    }

    /**
     * 经 Redis 频道转发给所有实例；Redis 不可用时只提示本实例
     *
     * @param signal 提示
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private void broadcast(InboxSignal signal) {
        try {
            redisTopicManager.publish(TOPIC, JsonUtils.toJson(signal));
        } catch (RuntimeException ex) {
            log.warn("站内提醒转发失败，只提示本实例的连接, tenantId={}, users={}", signal.tenantId(), signal.userIds().size(), ex);
            pushLocal(signal);
        }
    }

    /**
     * 切换租户后关闭这次登录的旧连接，前端会按新工作区重新连接；其他实例上的连接由心跳关闭
     *
     * @param event 租户切换事件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @EventListener
    public void onTenantSwitched(TenantSwitchedEvent event) {
        connections.values().stream()
            .filter(connection -> Objects.equals(connection.tokenValue(), event.getTokenValue()))
            .toList()
            .forEach(this::close);
    }

    /**
     * 应用关闭时停止心跳并关闭本实例的连接，前端随后连到其他实例
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @PreDestroy
    public synchronized void shutdown() {
        if (heartbeat != null) {
            heartbeat.cancel(false);
        }
        List.copyOf(connections.values()).forEach(this::close);
    }

    /**
     * 第一次建立连接时订阅其他实例转发的提示并启动心跳
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private synchronized void startIfNeeded() {
        if (heartbeat != null) {
            return;
        }
        redisTopicManager.subscribe(TOPIC, this::handleTopic);
        heartbeat = messagePushScheduler.scheduleAtFixedRate(() -> beat(Instant.now()), HEARTBEAT_INTERVAL);
    }

    /**
     * 处理其他实例转发来的提示
     *
     * @param payload 提示内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private void handleTopic(String payload) {
        InboxSignal signal = JsonUtils.fromJson(payload, InboxSignal.class);
        if (signal == null || signal.userIds() == null) {
            return;
        }

        pushLocal(signal);
    }

    /**
     * 提示本实例中属于这些用户、且所在工作区与消息一致的连接
     *
     * @param signal 提示
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private void pushLocal(InboxSignal signal) {
        String eventName = eventName(signal);
        String data = eventData(signal, eventName);
        connections.values().stream()
            .filter(connection -> signal.userIds().contains(connection.userId())
                && Objects.equals(signal.tenantId(), connection.tenantId()))
            .forEach(connection -> send(connection, eventName, data));
    }

    /**
     * 提示对应的事件名；带任务的是任务提示，其余按变化的页签命名
     *
     * @param signal 提示
     * @return {@link String} 事件名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static String eventName(InboxSignal signal) {
        if (signal.task() != null) {
            return TASK_EVENT;
        }
        return signal.kind().name().toLowerCase(Locale.ROOT);
    }

    /**
     * 提示的事件数据：任务提示为任务状态，涉及待办类站内信时为 todo，其余为事件名；前端只在收到 todo 时刷新待办
     *
     * @param signal    提示
     * @param eventName 事件名
     * @return {@link String} 事件数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static String eventData(InboxSignal signal, String eventName) {
        if (signal.task() != null) {
            return JsonUtils.toJson(signal.task());
        }
        return signal.todo() ? TODO_DATA : eventName;
    }

    /**
     * 心跳：先核对登录和工作区，失效或到期的连接关闭，其余发送注释行保持连接
     *
     * @param now 本次心跳的时间，据此判断连接是否到期
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    void beat(Instant now) {
        // 1. 同一令牌的多个标签页只核对一次登录态，会话上下文一次批量读出
        List<Connection> current = List.copyOf(connections.values());
        Set<String> loggedIn = current.stream().map(Connection::tokenValue).distinct()
            .filter(tokenValue -> StpUtil.getLoginIdByToken(tokenValue) != null)
            .collect(Collectors.toSet());
        Map<String, UserContext.Session> sessions = loggedIn.isEmpty() ? Map.of() : sessionContextCache.getAll(loggedIn);

        // 2. 失效或到期的连接正常关闭，前端重连后补查；其余发送注释行保持连接
        Instant expiredBefore = now.minus(CONNECTION_TIMEOUT);
        for (Connection connection : current) {
            if (!stillValid(connection, loggedIn, sessions) || connection.connectedAt().isBefore(expiredBefore)) {
                close(connection);
                continue;
            }
            try {
                connection.emitter().send(SseEmitter.event().comment("ping"));
            } catch (IOException | IllegalStateException ex) {
                connections.remove(connection.id());
            }
        }
    }

    /**
     * 登录令牌仍有效，且令牌当前绑定的工作区与连接一致；会话缓存缺失时只按登录态判断
     *
     * @param connection 连接
     * @param loggedIn   仍处于登录状态的令牌
     * @param sessions   令牌到会话上下文
     * @return {@code boolean} 仍可继续推送
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private static boolean stillValid(Connection connection, Set<String> loggedIn, Map<String, UserContext.Session> sessions) {
        if (!loggedIn.contains(connection.tokenValue())) {
            return false;
        }
        UserContext.Session session = sessions.get(connection.tokenValue());
        return session == null || Objects.equals(session.tenantId(), connection.tenantId());
    }

    /**
     * 发送一次提示，发送失败说明连接已断开，直接移除
     *
     * @param connection 连接
     * @param eventName  事件名
     * @param data       事件数据，收件箱提示与事件名相同，任务提示为任务的状态和计数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private void send(Connection connection, String eventName, String data) {
        try {
            connection.emitter().send(SseEmitter.event().name(eventName).data(data));
        } catch (IOException | IllegalStateException ex) {
            connections.remove(connection.id());
        }
    }

    /**
     * 关闭并移除连接
     *
     * @param connection 连接
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private void close(Connection connection) {
        connections.remove(connection.id());
        try {
            connection.emitter().complete();
        } catch (IllegalStateException ex) {
            log.debug("站内提醒连接已关闭, id={}", connection.id());
        }
    }

    /**
     * 本实例的一条连接
     *
     * @param id          连接 ID
     * @param userId      用户 ID
     * @param tenantId    连接时所在工作区，平台为空
     * @param tokenValue  登录令牌
     * @param connectedAt 建立连接的时间，心跳据此关闭到期的连接
     * @param emitter     SSE 连接
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    @Builder
    private record Connection(String id, Long userId, Long tenantId, String tokenValue, Instant connectedAt,
                              SseEmitter emitter) {
    }

    /**
     * 多实例之间转发的提示，只含工作区、用户，以及页签或任务
     *
     * @param tenantId 消息或任务所属工作区，平台为空
     * @param userIds  要提示的用户
     * @param kind     有变化的页签，任务提示为空
     * @param todo     是否涉及待办类站内信
     * @param task     任务的状态和计数，收件箱提示为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    record InboxSignal(Long tenantId, Set<Long> userIds, MessageInboxKind kind, boolean todo, TaskSignal task) {
    }

    /**
     * 推送给前端的任务状态和计数，ID 写成字符串，避免前端数字精度丢失
     *
     * @param id        任务 ID
     * @param status    状态
     * @param total     处理对象总数
     * @param succeeded 成功数
     * @param failed    失败数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    record TaskSignal(String id, String status, int total, int succeeded, int failed) {
    }
}
