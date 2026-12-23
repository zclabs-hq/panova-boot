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

package cn.zclabs.panova.modules.system.controller.vo.setting;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 回收站策略设置结果
 *
 * @param retentionDays 回收站保留天数（0 表示永久保留不自动清理）
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Schema(title = "回收站策略")
public record SysRecycleBinSettingVO(
    int retentionDays
) implements Serializable {

    @Serial
    private static final long serialVersionUID = -6143829174620519384L;
}
