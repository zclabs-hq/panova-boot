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
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 修改存储配置请求；标识和驱动不可修改，密钥留空表示保持原值
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
@Getter
@Setter
@Schema(title = "存储配置修改请求", description = "修改名称、配置项和备注；密钥留空保持原值。")
public class SysFileStorageUpdateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 4632179506733409112L;

    /**
     * 配置 ID
     */
    @NotNull(message = "{file.storage.validation.id.required}")
    @Schema(title = "配置 ID", description = "存储配置的唯一编号。", example = "1888888888888888888")
    private Long id;

    /**
     * 乐观锁版本号
     */
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号", description = "读取时的版本号，用于识别并发修改。", example = "0")
    private Integer version;

    /**
     * 显示名称
     */
    @NotBlank(message = "{file.storage.validation.name.required}")
    @Size(max = 64, message = "{file.storage.validation.name.max-length}")
    @Schema(title = "名称", description = "在文件管理中展示的名称。", example = "业务对象存储")
    private String name;

    /**
     * 驱动配置项；密钥字段留空表示保持原值
     */
    @Schema(title = "配置项", description = "按驱动字段描述填写的配置；密钥字段留空表示保持原值。")
    private Map<String, String> config = new LinkedHashMap<>();

    /**
     * 需要清除的密钥字段
     */
    @Schema(title = "清除的密钥", description = "需要清除原值的可选密钥字段。", example = "[]")
    private List<String> clearedSecrets = new ArrayList<>();

    /**
     * 备注
     */
    @Size(max = 256, message = "{common.validation.remark.size}")
    @Schema(title = "备注", description = "存储用途说明。", example = "销售附件")
    private String remark;
}
