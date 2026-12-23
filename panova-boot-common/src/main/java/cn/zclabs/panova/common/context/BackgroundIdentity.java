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

package cn.zclabs.panova.common.context;

import cn.zclabs.panova.common.enums.LogSource;
import cn.zclabs.panova.common.util.UuidUtils;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.MDC;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * 为没有登录请求的后台代码设置执行身份，结束或异常时恢复原上下文
 * {@code runAsPlatform / runInWorkspace} 以系统用户执行定时任务，来源标记为 {@link LogSource#JOB}，数据范围不受限，并生成独立 traceId；
 * {@code callAsInitiator} 在后台任务内改用发起人的身份、权限和数据范围执行
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class BackgroundIdentity {

    /**
     * 后台任务按发起人执行时使用的权限
     */
    private static final ScopedThreadLocal<List<String>> INITIATOR_PERMISSIONS = new ScopedThreadLocal<>();

    /**
     * 读取当前后台任务发起人的权限
     *
     * @return {@link List} 当前任务发起人的权限，未绑定发起人时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static List<String> initiatorPermissions() {
        return INITIATOR_PERMISSIONS.peek();
    }

    /**
     * 供 {@link ThreadContext} 在其他线程恢复发起人权限；传入 {@code null} 等同清理
     *
     * @param permissions 捕获时的发起人权限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    static void restoreInitiatorPermissions(List<String> permissions) {
        INITIATOR_PERMISSIONS.set(permissions);
    }

    /**
     * 供 {@link ThreadContext#clearAll()} 清理当前线程的发起人权限
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    static void clearInitiatorPermissions() {
        INITIATOR_PERMISSIONS.clear();
    }

    /**
     * 在任务工作区内按发起人的角色和数据范围执行业务，结束后恢复任务身份
     * 发起人使用当前任务绑定的会话，组织和部门取自该会话
     *
     * @param user        执行前复核的用户身份
     * @param permissions 当前工作区的有效按钮权限
     * @param action      业务操作
     * @param <T>         返回类型
     * @return {@code T} 按发起人身份执行操作的结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static <T> T callAsInitiator(UserContext user, List<String> permissions, Supplier<T> action) {
        UserContext initiator = user.withSession(UserContextHolder.get().session());
        return INITIATOR_PERMISSIONS.callWith(permissions, () -> UserContextHolder.callWith(initiator,
            () -> DataScopeContextHolder.callWith(DataScopeContext.scoped(), action)));
    }

    /**
     * 以平台身份运行系统任务
     *
     * @param jobName 任务名称（用于审计）
     * @param action  任务逻辑
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static void runAsPlatform(String jobName, Runnable action) {
        runInWorkspace(jobName, null, action);
    }

    /**
     * 以系统用户在数据所属的工作区运行任务，租户 ID 为空时使用平台工作区
     *
     * @param jobName  任务名称（用于审计）
     * @param tenantId 数据所属租户，平台为空
     * @param action   任务逻辑
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static void runInWorkspace(String jobName, Long tenantId, Runnable action) {
        callInWorkspace(jobName, tenantId, () -> {
            action.run();
            return null;
        });
    }

    /**
     * 以平台身份执行有返回值的系统任务
     *
     * @param jobName 任务名称（用于审计）
     * @param action  任务逻辑
     * @param <T>     返回值类型
     * @return {@code T} 任务执行结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static <T> T callAsPlatform(String jobName, Supplier<T> action) {
        return callInWorkspace(jobName, null, action);
    }

    /**
     * 以系统用户在指定工作区执行任务，并使用不受限数据范围
     * 每次生成新 traceId，结束或异常时恢复原上下文
     *
     * @param jobName  任务名称（用于审计），不能为空
     * @param tenantId 数据所属租户，平台为空
     * @param action   任务逻辑
     * @param <T>      返回值类型
     * @return {@code T} 任务执行结果
     * @throws IllegalArgumentException 未声明任务名时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static <T> T callInWorkspace(String jobName, Long tenantId, Supplier<T> action) {
        // 1. 校验日志所需的任务名，确定任务会话
        if (StringUtils.isBlank(jobName)) {
            throw new IllegalArgumentException("系统任务必须声明任务名，禁止匿名执行");
        }

        // 当前会话属于同一租户时沿用，否则创建仅含工作区的会话
        UserContext.Session current = UserContextHolder.peekSession();
        UserContext.Session session = current != null && current.isTenant() && Objects.equals(current.tenantId(), tenantId)
            ? current : UserContext.Session.workspace(tenantId);

        // 2. 保存外层任务的发起人权限和 traceId，为本次任务生成独立的 traceId
        var previousPermissions = INITIATOR_PERMISSIONS.peek();
        INITIATOR_PERMISSIONS.clear();
        String previousTraceId = MDC.get(ThreadContext.TRACE_ID_MDC_KEY);
        MDC.put(ThreadContext.TRACE_ID_MDC_KEY, UuidUtils.compactUuid());
        try {
            // 3. 绑定系统用户、任务来源和不受限的数据范围，执行完成后恢复原绑定
            return UserContextHolder.callWith(UserContext.ofSystem().withSession(session), () ->
                OriginContextHolder.callWith(OriginContext.job(jobName), () ->
                    DataScopeContextHolder.callWith(DataScopeContext.unscoped(), action)));
        } finally {
            // 4. 恢复外层的发起人权限与 traceId
            INITIATOR_PERMISSIONS.set(previousPermissions);
            if (StringUtils.isNotEmpty(previousTraceId)) {
                MDC.put(ThreadContext.TRACE_ID_MDC_KEY, previousTraceId);
            } else {
                MDC.remove(ThreadContext.TRACE_ID_MDC_KEY);
            }
        }
    }
}
