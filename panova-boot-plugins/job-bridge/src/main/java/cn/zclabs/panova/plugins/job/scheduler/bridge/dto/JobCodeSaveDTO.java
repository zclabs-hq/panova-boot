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

package cn.zclabs.panova.plugins.job.scheduler.bridge.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * 当前任务代码
 *
 * @param glueSource 代码正文
 * @param glueRemark 代码备注
 * @param version    所属任务的乐观锁版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public record JobCodeSaveDTO(@NotBlank String glueSource, @NotBlank String glueRemark,
                             @NotNull(message = "{common.validation.version.required}")
                             @Min(value = 0, message = "{common.validation.version.required}") Integer version) {
}
