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

package cn.zclabs.panova.modules.system.application.dto.message;

import cn.zclabs.panova.common.enums.MessageChannel;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * 在场景配置页新建模板，新建后即关联到该场景
 *
 * @param sceneCode      关联的场景编码
 * @param code           模板编码，发送接口和场景按编码引用，创建后不能修改
 * @param name           模板名称
 * @param locales        已选语言
 * @param defaultLocale  默认语言
 * @param contents       各渠道、各语言的内容
 * @param smsChannelCode 短信配置所属的渠道账号
 * @param remark         备注
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Schema(title = "新建模板请求", description = "新建后关联到当前工作区的该场景，默认模板不变。")
public record SysMessageTemplateCreateDTO(
    @NotBlank(message = "{message.validation.template-scene.required}")
    @Schema(title = "场景编码", example = "sales.order.approved") String sceneCode,
    @NotBlank(message = "{message.validation.template-code.required}")
    @Size(max = 64, message = "{message.validation.template-code.size}")
    @Pattern(regexp = CODE_PATTERN, message = "{message.validation.template-code.pattern}")
    @Schema(title = "模板编码", description = "同一工作区内唯一，租户不能使用平台已有的编码，创建后不能修改。", example = "sales.order.approved.brief") String code,
    @NotBlank(message = "{message.validation.template-name.required}")
    @Size(max = 100, message = "{message.validation.template-name.size}")
    @Schema(title = "模板名称", description = "同一工作区内唯一。", example = "订单审核通过（简洁版）") String name,
    @NotEmpty(message = "{message.validation.locales.required}")
    @Schema(title = "已选语言", example = "[\"zh-CN\", \"en-US\"]") List<@NotBlank(message = "{message.validation.locales.required}") String> locales,
    @NotBlank(message = "{message.validation.default-locale.required}")
    @Schema(title = "默认语言", example = "zh-CN") String defaultLocale,
    @NotNull(message = "{message.validation.contents.required}")
    @Schema(title = "内容", description = "渠道 → 语言 → 内容。") Map<MessageChannel, Map<String, @Valid SysMessageTemplateContentDTO>> contents,
    @Size(max = 64, message = "{message.validation.channel-code.size}")
    @Schema(title = "短信账号编码", description = "关联的场景启用短信时必填，须与场景使用的短信账号一致。") String smsChannelCode,
    @Size(max = 500, message = "{common.validation.remark.size}")
    @Schema(title = "备注") String remark)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = 7706352918843027161L;

    /**
     * 模板编码格式：小写字母开头，由小写字母、数字、短横线组成，用点分段
     */
    public static final String CODE_PATTERN = "[a-z][a-z0-9-]*(\\.[a-z0-9][a-z0-9-]*)*";

}
