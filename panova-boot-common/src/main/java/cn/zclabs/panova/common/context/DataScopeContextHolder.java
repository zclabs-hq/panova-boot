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

import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.function.Supplier;

/**
 * 当前线程的数据范围上下文
 * <p>
 * MVC 入口为已认证请求写入上下文，请求结束后清理，{@link #get()} 返回 {@code null} 表示尚未建立
 * <p>
 * 业务代码需要临时关闭数据权限时用 {@link #runUnscoped} / {@link #callUnscoped}，
 * 需要按 WRITE 规则读取待操作记录时用 {@link #callWithWriteRules}，结束后都会恢复原数据范围
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class DataScopeContextHolder {

    /**
     * 当前线程的数据范围绑定，临时切换结束后可恢复原值
     */
    private static final ScopedThreadLocal<DataScopeContext> HOLDER = new ScopedThreadLocal<>();

    /**
     * 写入当前线程的数据范围上下文
     *
     * @param context 未参与或已参与状态；传 {@code null} 等于清理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static void set(DataScopeContext context) {
        HOLDER.set(context);
    }

    /**
     * 读取当前线程的数据范围上下文
     *
     * @return {@link DataScopeContext} 已写入的上下文；尚未建立时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static DataScopeContext get() {
        // 读取原始 ThreadLocal 值，上下文未建立时保持为空，不能回退为 UNSCOPED
        return HOLDER.peek();
    }

    /**
     * 判断当前线程是否已经写入过数据范围上下文
     *
     * @return {@code boolean} 已写入时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static boolean isPresent() {
        return HOLDER.isPresent();
    }

    /**
     * 在指定数据范围中执行动作，结束后恢复进入前的绑定状态
     * <p>
     * 仅供受控豁免和系统任务编排使用
     *
     * @param context 临时数据范围上下文
     * @param action  要执行的动作
     * @param <T>     返回值类型
     * @return {@code T} 动作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    static <T> T callWith(DataScopeContext context, Supplier<T> action) {
        return HOLDER.callWith(context, action);
    }

    /**
     * 临时关闭当前线程的数据权限执行动作，结束后恢复原数据范围
     * <p>
     * 只切换数据范围，租户隔离仍然生效；支持嵌套调用
     *
     * @param action 要执行的动作
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static void runUnscoped(Runnable action) {
        callUnscoped(() -> {
            action.run();
            return null;
        });
    }

    /**
     * 临时关闭当前线程的数据权限执行动作并返回结果，动作抛出异常时同样恢复原数据范围
     *
     * @param action 要执行的动作
     * @param <T>    返回值类型
     * @return {@code T} 动作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static <T> T callUnscoped(Supplier<T> action) {
        // 只换数据范围，不换租户，进入前没有上下文时，结束后仍然没有，不会留下一层虚假的 UNSCOPED
        return callWith(DataScopeContext.unscoped(), action);
    }

    /**
     * 按当前用户的 WRITE 规则执行查询，结束后恢复原数据范围
     * <p>
     * 用于非 SQL 操作前的授权，以及事务内检查新增、迁组后的记录；
     * 不会把未建立的上下文变成已授权上下文，系统任务已有的 UNSCOPED 豁免保持不变
     *
     * @param action 查询动作
     * @param <T>    返回值类型
     * @return {@code T} 查询结果
     * @throws BizException 当前线程尚未建立完整的数据范围时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static <T> T callWithWriteRules(Supplier<T> action) {
        DataScopeContext context = get();
        if (context == null || !context.isComplete()) {
            throw BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED);
        }
        if (context.isUnscoped()) {
            return action.get();
        }
        return callWith(DataScopeContext.scopedWrite(), action);
    }

    /**
     * 清理当前线程的数据范围上下文
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static void clear() {
        HOLDER.clear();
    }
}
