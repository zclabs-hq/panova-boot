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

package cn.zclabs.panova.plugins.log.storage.api.dto;

import cn.zclabs.panova.common.context.OriginContext;
import cn.zclabs.panova.common.context.ThreadContext;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.enums.LogSource;
import cn.zclabs.panova.common.util.UuidUtils;
import lombok.Builder;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 各类 Java 日志共用的身份、来源和追踪信息，由 {@link #capture} 组装
 *
 * @param id           日志 UUID，由 Java 采集端生成，不为空
 * @param occurredAt   事件发生时间，由调用方传入；接口日志取 endedAt
 * @param recordedAt   日志头生成时间，兼作分区键
 * @param traceId      请求或任务追踪标识，可空
 * @param tenantId     归属租户；空表示平台后台或尚未绑定租户
 * @param actorId      真实操作人；无登录上下文时可空
 * @param actorName    操作人姓名或账号，可空
 * @param source       来源
 * @param clientIp     来源 IP，取不到时为 null
 * @param clientRegion IP 归属地，组装时为 null；查询无结果时写入空字符串；IP 为空时不补全
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Builder(toBuilder = true)
public record LogHeaderDTO(
    UUID id,
    Instant occurredAt,
    Instant recordedAt,
    String traceId,
    Long tenantId,
    Long actorId,
    String actorName,
    LogSource source,
    String clientIp,
    String clientRegion) {

    /**
     * 从线程上下文组装日志头，代入时记录真实操作人
     * 来源未设置时使用 {@link LogSource#SYSTEM}，仅租户工作区写入租户 ID
     *
     * @param context    调用线程的上下文
     * @param occurredAt 事件发生时间
     * @param clientIp   来源 IP，不在请求中时为空
     * @return {@link LogHeaderDTO} 日志头，归属地留空，由写入前补全
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public static LogHeaderDTO capture(ThreadContext context, Instant occurredAt, String clientIp) {
        // 1. 代入时记真实操作人，被代入的用户写入公共 context 项
        UserContext user = context.userContext();
        Long actorId = user == null ? null : user.userId();
        String actorName = user == null ? null : user.realName();
        OriginContext origin = context.originContext();
        if (origin != null && origin.impersonator() != null) {
            actorId = origin.impersonator().operatorUserId();
            actorName = origin.impersonator().operatorName();
        }

        // 2. 来源以入口设置的值为准，平台身份不写租户
        LogSource source = origin == null ? LogSource.SYSTEM : origin.source();
        UserContext.Session session = user == null ? null : user.session();
        Long tenantId = session != null && session.isTenant() ? session.tenantId() : null;
        return LogHeaderDTO.builder()
            .id(UuidUtils.generateV7())
            .occurredAt(occurredAt)
            .recordedAt(Instant.now())
            .traceId(context.traceId())
            .tenantId(tenantId)
            .actorId(actorId)
            .actorName(actorName)
            .source(source)
            .clientIp(clientIp)
            .build();
    }

    /**
     * 各类日志 context 中共有的排查字段：实例标识、系统任务名、开放应用 ID，代入时另有被代入用户的 ID 和姓名、代入会话
     * 被代入用户的姓名在写入时记下，读取时不再跨模块查询用户
     *
     * @param context    调用线程的上下文
     * @param instanceId 当前应用实例标识
     * @return {@link Map} 新建的可修改 Map，调用方可继续追加本事件的字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public static Map<String, Object> commonContext(ThreadContext context, String instanceId) {
        Map<String, Object> commonContext = new LinkedHashMap<>();
        commonContext.put("instance_id", instanceId);
        OriginContext origin = context.originContext();
        if (origin != null && origin.jobName() != null) {
            commonContext.put("job_name", origin.jobName());
        }
        if (origin != null && origin.appId() != null) {
            commonContext.put("app_id", origin.appId());
        }
        // 代入时操作人是真实操作人，这里补上生效身份和代入会话，保留两者的区别
        if (origin != null && origin.impersonator() != null) {
            if (context.userContext() != null) {
                commonContext.put("effective_user_id", context.userContext().userId());
                commonContext.put("effective_user_name", context.userContext().realName());
            }
            commonContext.put("impersonation_session_id", origin.impersonator().sessionId());
        }
        return commonContext;
    }

    /**
     * 使用接口入口已分配的 ID
     *
     * @param id 日志 ID
     * @return {@link LogHeaderDTO} 使用指定 ID 的日志头
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public LogHeaderDTO withId(UUID id) {
        return toBuilder()
            .id(id)
            .build();
    }

    /**
     * 替换事件发生时间；接口日志在请求开始时组装日志头，结束时改为结束时间
     *
     * @param occurredAt 事件发生时间
     * @return {@link LogHeaderDTO} 更新后的日志头
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public LogHeaderDTO withOccurredAt(Instant occurredAt) {
        return toBuilder()
            .occurredAt(occurredAt)
            .build();
    }

    /**
     * 替换 IP 归属地，供写入线程补全
     *
     * @param clientRegion IP 归属地
     * @return {@link LogHeaderDTO} 更新后的日志头
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public LogHeaderDTO withClientRegion(String clientRegion) {
        return toBuilder()
            .clientRegion(clientRegion)
            .build();
    }

    /**
     * 替换操作人，登录和刷新时线程里还没有 UserContext
     *
     * @param actorId   操作人 ID
     * @param actorName 操作人姓名或账号
     * @return {@link LogHeaderDTO} 更新后的日志头
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public LogHeaderDTO withActor(Long actorId, String actorName) {
        return toBuilder()
            .actorId(actorId)
            .actorName(actorName)
            .build();
    }

    /**
     * 替换租户；空租户按平台可见
     *
     * @param tenantId 租户 ID
     * @return {@link LogHeaderDTO} 更新后的日志头
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public LogHeaderDTO withTenant(Long tenantId) {
        return toBuilder()
            .tenantId(tenantId)
            .build();
    }
}
