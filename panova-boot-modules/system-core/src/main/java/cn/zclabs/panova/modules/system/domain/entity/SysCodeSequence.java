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

package cn.zclabs.panova.modules.system.domain.entity;

import lombok.*;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.Map;

/**
 * 计数键及其当前流水值，计数键由周期值和各计数维度的输出值组成
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SysCodeSequence implements Serializable {

    @Serial
    private static final long serialVersionUID = 5129403387745560713L;

    /**
     * 周期值，不重置时为空字符串
     */
    private String periodValue;

    /**
     * 各计数维度在编号上实际输出的值，键为变量编码，没有维度时为空
     */
    private Map<String, String> dimensions;

    /**
     * 已发出的最大流水值
     */
    private long currentValue;

    /**
     * 最近一次取号或设置的时间
     */
    private Instant updatedAt;
}
