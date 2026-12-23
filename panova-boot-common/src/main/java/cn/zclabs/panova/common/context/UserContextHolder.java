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

import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.time.TimeZones;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.ZoneId;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * 通过 ThreadLocal 读取和绑定当前线程的用户信息，租户 ID 和工作区类型取自绑定的会话
 * 未绑定时 {@link #get()} 返回系统用户加平台会话，后台任务仍需通过 {@link BackgroundIdentity} 指定工作区
 * <p>
 * 典型使用场景：
 * <ol>
 * <li>认证拦截器调用 {@link #set(UserContext)} 设置当前用户</li>
 * <li>业务层调用 {@link #get()} 或 {@link #require()} 获取用户信息</li>
 * <li>请求结束后由拦截器 afterCompletion 调用 {@link #clear()} 清理</li>
 * </ol>
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class UserContextHolder {

    /**
     * 当前线程的用户身份绑定，临时切换结束后可恢复原值
     */
    private static final ScopedThreadLocal<UserContext> HOLDER = new ScopedThreadLocal<>();

    /**
     * 设置当前线程的用户上下文（由认证拦截器调用）
     *
     * @param context 用户上下文；为空时按清理处理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static void set(UserContext context) {
        HOLDER.set(context);
    }

    /**
     * 获取当前线程的用户上下文（若未设置，返回系统用户加平台会话）
     *
     * @return {@link UserContext} 用户上下文，永不为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static UserContext get() {
        return Objects.requireNonNullElseGet(HOLDER.peek(), UserContext::ofSystem);
    }

    /**
     * 获取当前线程已绑定的用户上下文，不使用系统用户默认值
     *
     * @return {@link UserContext} 用户上下文
     * @throws IllegalStateException 当前线程未绑定用户上下文时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static UserContext require() {
        UserContext ctx = HOLDER.peek();
        return Optional.ofNullable(ctx).orElseThrow(() -> new IllegalStateException("当前请求未认证，无法获取用户上下文"));
    }

    /**
     * 读取当前用户配置的时区，供按用户当地日期统计和展示时间使用
     *
     * @return {@link ZoneId} 当前用户时区
     * @throws IllegalStateException 当前线程没有绑定用户时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static ZoneId zoneId() {
        return TimeZones.zoneOf(require().timeZone());
    }

    /**
     * 获取当前用户 ID（便捷方法）
     *
     * @return {@link Long} 用户 ID；未认证时返回系统用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static Long userId() {
        return get().userId();
    }

    /**
     * 读取当前执行的会话；未绑定用户时为平台会话
     *
     * @return {@link UserContext.Session} 当前会话，永不为 null
     * @throws IllegalStateException 已绑定的用户没有会话时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public static UserContext.Session session() {
        UserContext.Session session = get().session();
        if (session == null) {
            throw new IllegalStateException("当前执行没有登录会话，无法确定所在工作区");
        }
        return session;
    }

    /**
     * 只查看实际绑定的会话，不使用 {@link #get()} 的平台会话默认值；用于判断工作区是否已经建立
     *
     * @return {@link UserContext.Session} 已绑定用户的会话；未绑定用户或用户没有会话时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public static UserContext.Session peekSession() {
        UserContext context = HOLDER.peek();
        return context == null ? null : context.session();
    }

    /**
     * 读取会话中的当前租户 ID
     *
     * @return {@link Long} 租户 ID；平台身份或未绑定用户时返回 null
     * @throws IllegalStateException 已绑定的用户没有会话时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static Long tenantId() {
        return session().tenantId();
    }

    /**
     * 读取当前会话的工作区类型，未指定类型时返回平台类型
     *
     * @return {@link WorkspaceType} 工作区类型，永不为 null
     * @throws IllegalStateException 已绑定的用户没有会话时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static WorkspaceType workspaceType() {
        return Objects.requireNonNullElse(session().contextType(), WorkspaceType.PLATFORM);
    }

    /**
     * 保持当前用户，临时进入平台工作区执行，结束或异常时恢复原绑定；不切换数据范围
     *
     * @param action 要执行的动作
     * @param <T>    返回值类型
     * @return {@code T} 动作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static <T> T callInPlatform(Supplier<T> action) {
        return callInWorkspace(null, action);
    }

    /**
     * 保持当前用户，临时进入平台工作区执行无返回值动作
     *
     * @param action 要执行的动作
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static void runInPlatform(Runnable action) {
        runInWorkspace(null, action);
    }

    /**
     * 保持当前用户，临时进入指定工作区执行，结束或异常时恢复原绑定；不切换数据范围
     * 临时会话只带工作区，不带组织、部门和岗位，审计不会补充归属
     *
     * @param tenantId 目标租户 ID；为 {@code null} 时进入平台工作区
     * @param action   要执行的动作
     * @param <T>      返回值类型
     * @return {@code T} 动作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static <T> T callInWorkspace(Long tenantId, Supplier<T> action) {
        return HOLDER.callWith(get().withSession(UserContext.Session.workspace(tenantId)), action);
    }

    /**
     * 保持当前用户，临时进入指定工作区执行无返回值动作
     *
     * @param tenantId 目标租户 ID；为 {@code null} 时进入平台工作区
     * @param action   要执行的动作
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static void runInWorkspace(Long tenantId, Runnable action) {
        callInWorkspace(tenantId, () -> {
            action.run();
            return null;
        });
    }

    /**
     * 判断当前线程是否已经写入真实用户；{@link #get()} 在未写入时会落到系统用户，不能用来判断已认证
     *
     * @return {@code boolean} 已写入用户时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static boolean isPresent() {
        return HOLDER.isPresent();
    }

    /**
     * 只查看当前线程实际绑定的用户上下文，不使用 {@link #get()} 的系统用户默认值
     * <p>
     * {@code peek} 可理解为“看一下实际放入了什么”：已绑定时返回该值，未绑定时返回 {@code null}
     * 需要区分“真实用户已建立”和“未建立但 {@code get()} 返回系统用户”时使用本方法
     *
     * @return {@link UserContext} 已写入的上下文；未设置时 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static UserContext peek() {
        return HOLDER.peek();
    }

    /**
     * 在指定用户上下文中执行动作，结束后恢复进入前的原始绑定状态
     * <p>
     * 仅供同包内的复合上下文编排使用；业务代码应通过认证入口建立用户上下文，不能自行切换当前用户
     *
     * @param context 临时用户上下文
     * @param action  要执行的动作
     * @param <T>     返回值类型
     * @return {@code T} 动作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    static <T> T callWith(UserContext context, Supplier<T> action) {
        return HOLDER.callWith(context, action);
    }

    /**
     * 清理当前线程的用户上下文（请求结束后必须调用，防止内存泄漏）
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static void clear() {
        HOLDER.clear();
    }
}
