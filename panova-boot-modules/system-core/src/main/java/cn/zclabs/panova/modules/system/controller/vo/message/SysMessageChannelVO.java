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

import cn.zclabs.panova.common.core.BaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.util.List;
import java.util.Map;

/**
 * 渠道账号，只返回非密钥配置和已填写的密钥键名
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@Getter
@Setter
@SuperBuilder
@Schema(title = "渠道账号", description = "渠道账号的编码、驱动、非密钥配置及状态。")
public class SysMessageChannelVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = 8163095412731608254L;

    /**
     * 账号编码
     */
    @Schema(title = "账号编码", description = "场景和投递记录引用的稳定编码。", example = "smtp-main")
    private String code;

    /**
     * 显示名称
     */
    @Schema(title = "名称", description = "在场景配置中展示的名称。", example = "公司邮箱")
    private String name;

    /**
     * 渠道类型
     */
    @Schema(title = "渠道类型", description = "EMAIL 或 SMS。", example = "EMAIL")
    private String channelType;

    /**
     * 驱动标识
     */
    @Schema(title = "驱动", description = "渠道驱动标识。", example = "smtp")
    private String provider;

    /**
     * 非密钥配置
     */
    @Schema(title = "配置项", description = "不含密钥的驱动配置。")
    private Map<String, String> config;

    /**
     * 已填写的密钥键名，不含密钥值
     */
    @Schema(title = "已填写的密钥", description = "已保存值的密钥字段名，不返回密钥内容。", example = "[\"password\"]")
    private List<String> secretKeys;

    /**
     * 是否该类型的默认账号
     */
    @Schema(title = "是否默认", description = "1 表示该渠道类型的默认账号。", example = "1")
    private Integer isDefault;

    /**
     * 每分钟发送上限
     */
    @Schema(title = "每分钟上限", description = "为空表示不限。", example = "60")
    private Integer rateLimit;

    /**
     * 状态
     */
    @Schema(title = "状态", description = "0 表示停用，1 表示启用。", example = "1")
    private Integer status;

    /**
     * 备注
     */
    @Schema(title = "备注", description = "账号用途说明。")
    private String remark;

    /**
     * 驱动是否已启用
     */
    @Schema(title = "驱动可用", description = "对应的渠道驱动插件是否已启用。", example = "true")
    private Boolean providerAvailable;
}
