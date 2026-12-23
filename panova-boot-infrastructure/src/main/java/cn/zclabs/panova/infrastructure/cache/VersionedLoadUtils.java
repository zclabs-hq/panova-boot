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

import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Supplier;

/**
 * 按共享版本核对的加载工具：加载前记下版本，加载后和写入后各核对一次，版本变化就重新加载，避免旧数据带着新版本被缓存或返回
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
public final class VersionedLoadUtils {

    private VersionedLoadUtils() {
    }

    /**
     * 在稳定的版本下加载并保存结果；重试次数不设上限，版本读取或加载失败直接向调用方抛出
     *
     * @param version 读取当前共享版本，每次核对都会重新调用
     * @param loader  每次调用都重新读取数据的加载器
     * @param saver   用加载前读到的版本保存结果；返回 {@code false} 表示本次不写缓存，直接返回结果、不再做写入后核对
     * @param <V>     版本类型，按 {@link Objects#equals(Object, Object)} 比较
     * @param <T>     结果类型
     * @return {@code T} 加载前后版本一致、且写入后版本未变的结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static <V, T> T loadStable(Supplier<V> version, Supplier<T> loader, BiPredicate<V, T> saver) {
        while (true) {
            // 1. 记下加载开始时的版本，再加载数据
            V before = version.get();
            T value = loader.get();

            // 2. 加载期间版本已变就重新加载，不保存旧结果
            if (!Objects.equals(before, version.get())) {
                continue;
            }

            // 3. 保存时使用加载前的版本；调用方不保存时直接返回
            if (!saver.test(before, value)) {
                return value;
            }

            // 4. 写入后版本已变则重新加载，不能给调用方返回已失效的结果
            if (Objects.equals(before, version.get())) {
                return value;
            }
        }
    }
}
