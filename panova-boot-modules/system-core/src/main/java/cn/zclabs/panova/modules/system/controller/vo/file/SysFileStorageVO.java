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

package cn.zclabs.panova.modules.system.controller.vo.file;

import cn.zclabs.panova.common.core.BaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.util.List;
import java.util.Map;

/**
 * 存储配置，只返回非密钥配置和已填写的密钥键名
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
@Getter
@Setter
@SuperBuilder
@Schema(title = "存储配置", description = "存储实例的标识、驱动、非密钥配置及状态。")
public class SysFileStorageVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = -6236620917434208113L;

    /**
     * 存储唯一标识，供文件记录和租户配置引用
     */
    @Schema(title = "存储标识", description = "文件记录引用的稳定标识。", example = "local-primary")
    private String code;

    /**
     * 显示名称
     */
    @Schema(title = "名称", description = "在文件管理中展示的名称。", example = "本地存储")
    private String name;

    /**
     * 驱动标识
     */
    @Schema(title = "存储驱动", description = "存储驱动标识。", example = "local")
    private String provider;

    /**
     * 非密钥配置
     */
    @Schema(title = "配置项", description = "不含密钥的驱动配置。")
    private Map<String, String> config;

    /**
     * 已填写的密钥键名，不含密钥值
     */
    @Schema(title = "已填写的密钥", description = "已保存值的密钥字段名，不返回密钥内容。", example = "[\"secretKey\"]")
    private List<String> secretKeys;

    /**
     * 是否平台默认存储
     */
    @Schema(title = "是否默认", description = "1 表示平台默认存储。", example = "1")
    private Integer isDefault;

    /**
     * 状态
     */
    @Schema(title = "状态", description = "0 表示停用（不接收新上传），1 表示启用。", example = "1")
    private Integer status;

    /**
     * 备注
     */
    @Schema(title = "备注", description = "存储用途说明。")
    private String remark;

    /**
     * 驱动是否已启用
     */
    @Schema(title = "驱动可用", description = "对应的存储驱动插件是否已启用。", example = "true")
    private Boolean providerAvailable;
}
