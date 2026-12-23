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

package cn.zclabs.panova.common.util;

import java.util.Objects;

/**
 * 在 Java 布尔值与数据库 {@code 0/1} 标记之间转换
 * <p>
 * 适用于“是否主项、是否固定、是否展示”等通用标记；业务状态仍应使用对应枚举
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
public final class FlagUtils {

    /**
     * 数据库布尔假值
     */
    private static final int FALSE_VALUE = 0;

    /**
     * 数据库布尔真值，仅此数值按 true 处理
     */
    private static final int TRUE_VALUE = 1;

    private FlagUtils() {
    }

    /**
     * 将布尔值转换为数据库标记
     *
     * @param value 布尔值
     * @return {@code true} 返回 1，否则返回 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static int toValue(boolean value) {
        return value ? TRUE_VALUE : FALSE_VALUE;
    }

    /**
     * 归一化可空数据库标记；空值使用布尔默认值，非法数字按 {@code false} 处理
     *
     * @param value        原始标记
     * @param defaultValue 空值对应的默认布尔值
     * @return {@code int} 只包含 0 或 1 的标记
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static int normalize(Integer value, boolean defaultValue) {
        return value == null ? toValue(defaultValue) : toValue(isTrue(value));
    }

    /**
     * 判断标记是否表示 {@code true}
     *
     * @param value 数据库标记
     * @return {@code boolean} 值为 1 时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static boolean isTrue(Integer value) {
        return Objects.equals(value, TRUE_VALUE);
    }

    /**
     * 判断标记是否为合法的 0 或 1
     *
     * @param value 数据库标记
     * @return {@code boolean} 值为 0 或 1 时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static boolean isValid(Integer value) {
        return Objects.equals(value, FALSE_VALUE) || isTrue(value);
    }

    /**
     * 判断标记是否不是合法的 0 或 1
     *
     * @param value 数据库标记
     * @return {@code boolean} 空值或非 0/1 时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static boolean isInvalid(Integer value) {
        return !isValid(value);
    }
}
