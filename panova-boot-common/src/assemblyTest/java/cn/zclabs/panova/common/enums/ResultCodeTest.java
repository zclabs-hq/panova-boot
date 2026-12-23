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

package cn.zclabs.panova.common.enums;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 业务结果码按前 3 位划分 401、403 段的判断边界
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class ResultCodeTest {

    @ParameterizedTest
    @CsvSource({
        "40099, false, false", "40100, true, false", "40199, true, false", "40200, false, false",
        "40299, false, false", "40300, false, true", "40399, false, true", "40400, false, false",
        "-40150, false, false"
    })
    void classifiesCodeSegments(int code, boolean unauthorized, boolean forbidden) {
        assertEquals(unauthorized, ResultCode.isUnauthorizedCode(code));
        assertEquals(forbidden, ResultCode.isForbiddenCode(code));
    }
}
