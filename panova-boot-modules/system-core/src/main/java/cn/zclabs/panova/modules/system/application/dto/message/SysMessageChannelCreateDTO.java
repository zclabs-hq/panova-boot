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

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 新建渠道账号请求；渠道类型由驱动决定，配置项由驱动的字段描述决定，未声明的键会被忽略
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@Getter
@Setter
@Schema(title = "渠道账号新建请求", description = "提交账号编码、驱动、驱动配置项和限速。")
public class SysMessageChannelCreateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -1934460815627302875L;

    /**
     * 账号编码，供场景配置和投递记录引用，创建后不可修改
     */
    @NotBlank(message = "{message.channel.validation.code.required}")
    @Pattern(regexp = "[a-zA-Z0-9_-]{1,64}", message = "{message.channel.validation.code.pattern}")
    @Schema(title = "账号编码", description = "场景和投递记录引用的稳定编码，创建后不可修改。", example = "smtp-main")
    private String code;

    /**
     * 显示名称
     */
    @NotBlank(message = "{message.channel.validation.name.required}")
    @Size(max = 100, message = "{message.channel.validation.name.max-length}")
    @Schema(title = "名称", description = "在场景配置中展示的名称。", example = "公司邮箱")
    private String name;

    /**
     * 驱动标识，创建后不可修改
     */
    @NotBlank(message = "{message.channel.validation.provider.required}")
    @Schema(title = "驱动", description = "已启用的渠道驱动标识。", example = "smtp")
    private String provider;

    /**
     * 驱动配置项，含密钥
     */
    @Schema(title = "配置项", description = "按驱动字段描述填写的配置，密钥字段加密保存。")
    private Map<String, String> config = new LinkedHashMap<>();

    /**
     * 每分钟发送上限，为空表示不限
     */
    @Min(value = 1, message = "{message.channel.validation.rate-limit.range}")
    @Max(value = 100000, message = "{message.channel.validation.rate-limit.range}")
    @Schema(title = "每分钟上限", description = "本账号每分钟最多发送的条数，为空表示不限。", example = "60")
    private Integer rateLimit;

    /**
     * 备注
     */
    @Size(max = 500, message = "{common.validation.remark.size}")
    @Schema(title = "备注", description = "账号用途说明。", example = "业务通知发件邮箱")
    private String remark;
}
