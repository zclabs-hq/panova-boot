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
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;

/**
 * 一条投递的完整接收地址
 *
 * @param value 完整邮箱或手机号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Builder
@Schema(title = "投递的完整地址", description = "投递明细中点眼睛图标查看，每次查看记入操作日志。")
public record SysMessageDeliveryAddressVO(
    @Schema(title = "完整地址", example = "zhangsan@example.com") String value) implements Serializable {

    @Serial
    private static final long serialVersionUID = 3809943145337981017L;
}
