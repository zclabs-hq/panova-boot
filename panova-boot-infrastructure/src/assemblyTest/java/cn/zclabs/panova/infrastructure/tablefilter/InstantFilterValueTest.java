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

package cn.zclabs.panova.infrastructure.tablefilter;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterLimits;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterValueParser;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 日期时间筛选按时间点比较，纯日期保持日历语义
 * @since 1.0.0 - 2026-06-14
 */
class InstantFilterValueTest {

    /**
     * 多值规则的上限，取代码内置值
     */
    private static final int MAX_MULTI_VALUES = TableFilterLimits.defaults().maxMultiValues();
    @Test
    void equivalentOffsetsProduceTheSameInstant() {
        var utc = TableFilterValueParser.parse("2026-09-23T02:00:00.123456Z", FilterOperator.EQ,
            FilterScalarType.DATETIME, "createdAt", MAX_MULTI_VALUES);
        var offset = TableFilterValueParser.parse("2026-09-23T10:00:00.123456+08:00", FilterOperator.EQ,
            FilterScalarType.DATETIME, "createdAt", MAX_MULTI_VALUES);
        assertEquals(Instant.parse("2026-09-23T02:00:00.123456Z"), utc);
        assertEquals(utc, offset);
    }

    @Test
    void datetimeWithoutOffsetIsRejected() {
        assertThrows(BizException.class, () -> TableFilterValueParser.parse("2026-09-23T10:00:00",
            FilterOperator.EQ, FilterScalarType.DATETIME, "createdAt", MAX_MULTI_VALUES));
    }

    @Test
    void dateRemainsALocalDate() {
        assertEquals(LocalDate.of(2026, 9, 23), TableFilterValueParser.parse("2026-09-23",
            FilterOperator.EQ, FilterScalarType.DATE, "establishedDate", MAX_MULTI_VALUES));
    }
}
