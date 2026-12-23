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

package cn.zclabs.panova.modules.log.application.dto;

import cn.zclabs.panova.common.core.PageQuery;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeRanges;
import cn.zclabs.panova.modules.log.domain.policy.LogQueryRangePolicy;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * 日志分页查询的公共条件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Getter
@Setter
@Schema(title = "日志查询公共条件", description = "时间范围和追踪标识。")
public class LogQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = 5844629392555673131L;

    /**
     * 按 recorded_at 过滤的半开时间范围，[开始, 结束)
     */
    @Schema(title = "记录时间范围", description = "[开始, 结束)，按 recorded_at 过滤。缺省为最近 7 天；超过两项拒绝。")
    private List<Instant> recordedAt;

    /**
     * 追踪标识
     */
    @Schema(title = "追踪标识", description = "按 trace_id 精确匹配。", example = "a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6")
    private String traceId;

    /**
     * 补齐默认时间范围并校验跨度
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public void applyDefaultRange() {
        this.recordedAt = rangeOrDefault(recordedAt, LogQueryRangePolicy.DEFAULT_LOOKBACK_DAYS);
    }

    /**
     * 补齐半开时间范围的缺项并校验跨度：结束缺省为当前时刻，开始缺省为结束前的指定天数
     *
     * @param range        时间范围，可为空或只有一项
     * @param lookbackDays 未指定开始时回看的天数
     * @return {@link List} 补齐后的 [开始, 结束)
     * @throws cn.zclabs.panova.common.exception.BizException 超过两项、开始不早于结束或跨度超过上限时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public static List<Instant> rangeOrDefault(List<Instant> range, int lookbackDays) {
        // 1. 只接受空、一项或两项，避免把多个时间窗塞进同一字段
        if (range != null && range.size() > 2) {
            throw BizException.i18n("log.query.range.invalid");
        }

        // 2. 以同一个结束时刻补齐默认范围
        Instant end = at(range, 1);
        Instant start = at(range, 0);
        if (end == null) {
            end = Instant.now();
        }
        if (start == null) {
            start = end.minus(lookbackDays, ChronoUnit.DAYS);
        }

        // 3. 拒绝开始不早于结束，以及精确时长超过上限的范围
        assertValidRange(start, end);
        return List.of(start, end);
    }

    /**
     * 校验半开时间窗，起点必须早于终点，精确时长不得超过 {@link LogQueryRangePolicy#MAX_QUERY_RANGE_DAYS} 天
     *
     * @param start 下界，含
     * @param end   上界，不含
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public static void assertValidRange(Instant start, Instant end) {
        if (!start.isBefore(end)) {
            throw BizException.i18n("log.query.range.invalid");
        }
        if (Duration.between(start, end).compareTo(Duration.ofDays(LogQueryRangePolicy.MAX_QUERY_RANGE_DAYS)) > 0) {
            throw BizException.i18n("log.query.range.too-long");
        }
    }

    /**
     * 读取半开区间的一端，缺该项时视为未指定
     *
     * @param range 时间范围
     * @param index 0 为下界（含），1 为上界（不含）
     * @return {@link Instant} 边界；缺项返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public static Instant at(List<Instant> range, int index) {
        return TimeRanges.at(range, index);
    }
}
