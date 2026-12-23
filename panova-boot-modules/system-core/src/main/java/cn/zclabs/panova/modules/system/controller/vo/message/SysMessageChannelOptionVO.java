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

package cn.zclabs.panova.modules.system.controller.vo.message;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 可绑定的渠道账号
 *
 * @param code        账号编码
 * @param name        账号名称
 * @param channelType 渠道类型
 * @param defaultFlag 是否该类型的默认账号
 * @param enabled     是否启用
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@Schema(title = "可绑定的渠道账号")
public record SysMessageChannelOptionVO(
    @Schema(title = "账号编码", example = "smtp-main") String code,
    @Schema(title = "账号名称", example = "公司邮箱") String name,
    @Schema(title = "渠道类型", example = "EMAIL") String channelType,
    @Schema(title = "是否默认账号") boolean defaultFlag,
    @Schema(title = "是否启用") boolean enabled) implements Serializable {

    @Serial
    private static final long serialVersionUID = -3127745093368120451L;

}
