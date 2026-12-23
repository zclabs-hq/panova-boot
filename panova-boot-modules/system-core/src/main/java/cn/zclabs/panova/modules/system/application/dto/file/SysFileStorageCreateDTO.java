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

package cn.zclabs.panova.modules.system.application.dto.file;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 新建存储配置请求；配置项由驱动的字段描述决定，未声明的键会被忽略
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
@Getter
@Setter
@Schema(title = "存储配置新建请求", description = "提交存储标识、驱动及驱动配置项。")
public class SysFileStorageCreateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -2571693021183627064L;

    /**
     * 存储唯一标识，供文件记录和租户配置引用，创建后不可修改
     */
    @NotBlank(message = "{file.storage.validation.code.required}")
    @Pattern(regexp = "[a-zA-Z0-9_-]{1,64}", message = "{file.storage.validation.code.pattern}")
    @Schema(title = "存储标识", description = "文件记录引用的稳定标识，创建后不可修改。", example = "rustfs-business")
    private String code;

    /**
     * 显示名称
     */
    @NotBlank(message = "{file.storage.validation.name.required}")
    @Size(max = 64, message = "{file.storage.validation.name.max-length}")
    @Schema(title = "名称", description = "在文件管理中展示的名称。", example = "业务对象存储")
    private String name;

    /**
     * 驱动标识，创建后不可修改
     */
    @NotBlank(message = "{file.storage.validation.provider.required}")
    @Schema(title = "存储驱动", description = "已启用的存储驱动标识。", example = "s3")
    private String provider;

    /**
     * 驱动配置项，含密钥
     */
    @Schema(title = "配置项", description = "按驱动字段描述填写的配置，密钥字段加密保存。")
    private Map<String, String> config = new LinkedHashMap<>();

    /**
     * 备注
     */
    @Size(max = 256, message = "{common.validation.remark.size}")
    @Schema(title = "备注", description = "存储用途说明。", example = "销售附件")
    private String remark;
}
