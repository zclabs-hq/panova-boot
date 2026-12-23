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
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 连接测试请求；提供账号 ID 时以已保存的配置为基础，未填写的密钥沿用原值
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@Getter
@Setter
@Schema(title = "渠道连接测试请求", description = "用表单中的配置连接服务商并完成认证，不发送消息。")
public class SysMessageChannelTestDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -6406385170125379513L;

    /**
     * 已保存的账号 ID，新建时为空
     */
    @Schema(title = "账号 ID", description = "编辑已有账号时填写，未填写的密钥沿用原值。", example = "1888888888888888888")
    private Long id;

    /**
     * 驱动标识，新建时必填，编辑时以已保存的为准
     */
    @Schema(title = "驱动", description = "新建时填写的渠道驱动标识。", example = "smtp")
    private String provider;

    /**
     * 驱动配置项
     */
    @Schema(title = "配置项", description = "按驱动字段描述填写的配置。")
    private Map<String, String> config = new LinkedHashMap<>();

    /**
     * 需要清除的密钥字段
     */
    @Schema(title = "清除的密钥", description = "测试时不使用原值的可选密钥字段。")
    private List<String> clearedSecrets = new ArrayList<>();
}
