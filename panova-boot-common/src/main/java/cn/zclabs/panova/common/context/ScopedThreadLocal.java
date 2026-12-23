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

import java.util.Objects;
import java.util.function.Supplier;

/**
 * 支持临时绑定和退出恢复的线程本地值
 * <p>
 * 每个实例独立管理一种值，set(null) 会清理当前线程的绑定
 * callWith 和 runWith 在动作结束后恢复原值，正常返回、异常和嵌套调用使用相同的恢复规则
 * 本类不提供业务默认值，也不会自动向其他线程传递数据
 *
 * @param <T> 线程本地值的类型
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
public final class ScopedThreadLocal<T> {

    /**
     * 当前实例在各线程中独立保存的值
     */
    private final ThreadLocal<T> holder = new ThreadLocal<>();

    /**
     * 写入当前线程；空值按清理处理，避免在线程池复用线程中保留值为空的 ThreadLocal 条目
     *
     * @param value 值；为空时清理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public void set(T value) {
        if (value == null) {
            clear();
            return;
        }
        holder.set(value);
    }

    /**
     * 读取底层原始值，不提供默认值
     *
     * @return {@code T} 已绑定的值；未绑定时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public T peek() {
        return holder.get();
    }

    /**
     * 判断当前线程是否已绑定值
     *
     * @return {@code boolean} 已绑定时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public boolean isPresent() {
        return holder.get() != null;
    }

    /**
     * 清理当前线程的值；线程池线程结束一次请求或任务时必须调用
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public void clear() {
        holder.remove();
    }

    /**
     * 临时绑定指定值并执行动作，结束后恢复原值，异常和嵌套调用同样恢复
     * <p>
     * 捕获使用 {@link #peek()}，不会把调用方的默认值误当成已绑定值；进入前未绑定时，结束后会调用
     * {@link #clear()}，不会把默认值写回 ThreadLocal
     *
     * @param value  临时值，不可为空
     * @param action 要执行的动作，不可为空
     * @param <R>    返回值类型
     * @return {@code R} 动作结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public <R> R callWith(T value, Supplier<R> action) {
        Objects.requireNonNull(value, "临时绑定值不能为空");
        Objects.requireNonNull(action, "执行动作不能为空");
        T previous = peek();
        try {
            set(value);
            return action.get();
        } finally {
            set(previous);
        }
    }

    /**
     * 临时绑定指定值并执行无返回值动作，结束后恢复原值
     *
     * @param value  临时值，不可为空
     * @param action 要执行的动作，不可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public void runWith(T value, Runnable action) {
        Objects.requireNonNull(action, "执行动作不能为空");
        callWith(value, () -> {
            action.run();
            return null;
        });
    }
}
