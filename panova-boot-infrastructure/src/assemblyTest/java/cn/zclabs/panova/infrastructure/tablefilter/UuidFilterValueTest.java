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

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * UUID 筛选值在 SQL 编译前应完成类型转换和校验
 * @since 1.0.0 - 2026-06-14
 */
class UuidFilterValueTest {

    /**
     * 多值规则的上限，取代码内置值
     */
    private static final int MAX_MULTI_VALUES = TableFilterLimits.defaults().maxMultiValues();

    @Test
    void validUuidIsBoundAsUuidInsteadOfText() {
        UUID id = UUID.randomUUID();

        assertEquals(id, TableFilterValueParser.parse(id.toString(), FilterOperator.EQ,
            FilterScalarType.UUID, "apiLogId", MAX_MULTI_VALUES));
    }

    @Test
    void invalidUuidIsRejectedBeforeSqlCompilation() {
        assertThrows(BizException.class, () -> TableFilterValueParser.parse("not-a-uuid", FilterOperator.EQ,
            FilterScalarType.UUID, "apiLogId", MAX_MULTI_VALUES));
    }
}
