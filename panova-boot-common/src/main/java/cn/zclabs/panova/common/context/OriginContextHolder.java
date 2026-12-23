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

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.function.Supplier;

/**
 * 保存当前线程的执行入口，临时切换后恢复原值，跨线程传播由 {@link ThreadContext} 负责
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class OriginContextHolder {

    /**
     * 当前线程的入口绑定，临时切换结束后可恢复原值
     */
    private static final ScopedThreadLocal<OriginContext> HOLDER = new ScopedThreadLocal<>();

    /**
     * 写入当前线程的执行入口
     *
     * @param context 执行入口；传 {@code null} 等于清理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static void set(OriginContext context) {
        HOLDER.set(context);
    }

    /**
     * 读取当前线程的执行入口
     *
     * @return {@link OriginContext} 已设置的入口；入口未设置时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static OriginContext get() {
        return HOLDER.peek();
    }

    /**
     * 在指定入口下执行动作，结束后恢复进入前的绑定状态，异常时同样恢复
     *
     * @param context 临时入口
     * @param action  要执行的动作
     * @param <T>     返回值类型
     * @return {@code T} 动作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    static <T> T callWith(OriginContext context, Supplier<T> action) {
        return HOLDER.callWith(context, action);
    }

    /**
     * 清理当前线程的执行入口
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static void clear() {
        HOLDER.clear();
    }
}
