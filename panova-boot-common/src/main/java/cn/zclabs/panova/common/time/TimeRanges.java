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

package cn.zclabs.panova.common.time;

import cn.zclabs.panova.common.exception.BizException;
import org.apache.commons.lang3.ObjectUtils;
import org.jetbrains.annotations.PropertyKey;

import java.time.Instant;
import java.util.List;

/**
 * 半开时间区间 {@code [开始, 结束)} 的读取与基础校验工具
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
public final class TimeRanges {

    /**
     * 工具类不创建实例
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private TimeRanges() {
    }

    /**
     * 读取半开区间的起点或终点，缺失时视为未指定
     *
     * @param range 时间范围
     * @param index 0 为下界（含），1 为上界（不含）
     * @return {@link Instant} 指定的时间边界，未指定或下标越界时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static Instant at(List<Instant> range, int index) {
        if (range == null || index < 0 || range.size() <= index) {
            return null;
        }
        return range.get(index);
    }

    /**
     * 读取半开区间的下界（含）
     *
     * @param range 时间范围
     * @return {@link Instant} 开始时间，未指定时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static Instant start(List<Instant> range) {
        return at(range, 0);
    }

    /**
     * 读取半开区间的上界（不含）
     *
     * @param range 时间范围
     * @return {@link Instant} 结束时间，未指定时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static Instant end(List<Instant> range) {
        return at(range, 1);
    }

    /**
     * 半开时间范围最多包含两项，同时指定起止时间时，开始时间必须早于结束时间
     *
     * @param range 待校验的时间范围，可为空或只含单边条件
     * @throws BizException 超过两项或开始时间不早于结束时间时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static void validateHalfOpen(List<Instant> range) {
        validateHalfOpen(range, "common.time-range.invalid");
    }

    /**
     * 校验半开时间范围，校验失败时使用指定的消息键
     *
     * @param range             待校验的时间范围，可为空或只含单边条件
     * @param invalidMessageKey 校验失败时使用的国际化消息键
     * @throws BizException 超过两项或开始时间不早于结束时间时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static void validateHalfOpen(List<Instant> range, @PropertyKey(resourceBundle = "i18n.messages") String invalidMessageKey) {
        if (ObjectUtils.isEmpty(range)) {
            return;
        }
        if (range.size() > 2) {
            throw BizException.i18n(invalidMessageKey);
        }
        Instant start = start(range);
        Instant end = end(range);
        if (start != null && end != null && !start.isBefore(end)) {
            throw BizException.i18n(invalidMessageKey);
        }
    }
}
