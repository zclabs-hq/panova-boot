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

import cn.zclabs.panova.common.enums.LogSource;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 执行入口：任务名只属于系统任务，补入代入人时保留来源和任务名
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
class OriginContextTest {

    @Test
    void jobNameIsRequiredForJobAndRejectedForOtherSources() {
        assertThrows(IllegalArgumentException.class, () -> OriginContext.job(null));
        assertThrows(IllegalArgumentException.class, () -> OriginContext.job(" "));
        assertThrows(IllegalArgumentException.class, () -> new OriginContext(LogSource.WEB, "job-a", null, null));
        assertNull(OriginContext.web().jobName());
    }

    @Test
    void withImpersonatorKeepsSourceAndJobName() {
        OriginContext.Impersonator operator = new OriginContext.Impersonator(1L, 2L, "操作人");
        OriginContext origin = OriginContext.job("job-a").withImpersonator(operator);

        assertEquals(LogSource.JOB, origin.source());
        assertEquals("job-a", origin.jobName());
        assertEquals(operator, origin.impersonator());
    }
}
