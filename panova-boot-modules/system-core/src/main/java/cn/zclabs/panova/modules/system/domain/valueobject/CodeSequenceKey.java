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

package cn.zclabs.panova.modules.system.domain.valueobject;

import java.util.Map;

/**
 * 编码规则的计数键，同一个键共用一条流水
 *
 * @param tenantId    租户 ID，平台为 {@code null}
 * @param ruleCode    规则编码
 * @param periodValue 周期值
 * @param dimensions  各计数维度的输出值，键为变量编码，没有维度时为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
public record CodeSequenceKey(Long tenantId, String ruleCode, String periodValue, Map<String, String> dimensions) {
}
