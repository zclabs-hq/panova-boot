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

package cn.zclabs.panova.common.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 金额的全局精度，与数据库的 {@code NUMERIC(18, 2)} 一致
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AmountLimits {

    /**
     * 小数位数
     */
    public static final int SCALE = 2;

    /**
     * 整数位数上限
     */
    public static final int INTEGER_DIGITS = 16;
}
