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
import java.util.List;

/**
 * 场景配置可关联的模板
 *
 * @param id             模板 ID，查看模板时使用
 * @param code           模板编码，场景按编码关联
 * @param name           模板名称，预置模板已翻译
 * @param platform       是否平台模板；租户可以关联但不能修改
 * @param locales        已选语言
 * @param smsChannelCode 短信配置所属的渠道账号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Schema(title = "可关联的模板")
public record SysMessageTemplateOptionVO(
    @Schema(title = "模板 ID") Long id,
    @Schema(title = "模板编码", example = "sales.order.approved") String code,
    @Schema(title = "模板名称") String name,
    @Schema(title = "是否平台模板") boolean platform,
    @Schema(title = "已选语言") List<String> locales,
    @Schema(title = "短信账号编码") String smsChannelCode) implements Serializable {

    @Serial
    private static final long serialVersionUID = 4471906632810573249L;
}
