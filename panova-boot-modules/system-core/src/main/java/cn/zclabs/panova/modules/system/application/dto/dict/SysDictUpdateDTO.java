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

package cn.zclabs.panova.modules.system.application.dto.dict;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 字典更新请求对象：内置字典仅平台管理员可改，不允许修改 code，仅可改 name、description、sort、status
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@Setter
@Schema(title = "字典更新请求", description = "用于提交字典的更新信息。")
public class SysDictUpdateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -2687975804200680284L;

    /**
     * 字典 ID
     */
    @NotNull(message = "{system.dict.validation.id.required}")
    @Schema(title = "字典 ID", description = "用于标识字典的唯一编号。", example = "1")
    private Long id;

    /**
     * 版本号（乐观锁）
     */
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号", description = "更新数据时携带的乐观锁版本号，用于识别并发修改。", example = "0")
    private Integer version;

    /**
     * 字典名称
     */
    @NotBlank(message = "{system.dict.validation.name.required}")
    @Schema(title = "字典名称", description = "用于展示和识别字典的名称。", example = "用户性别")
    private String name;

    /**
     * 描述
     */
    @Schema(title = "字典描述", description = "对字典用途和取值范围的补充说明。", example = "用户性别枚举")
    private String description;

    /**
     * 排序值
     */
    @Schema(title = "排序值", description = "控制同级数据的展示顺序，数值越小越靠前。", example = "0")
    private Integer sort;

    /**
     * 状态：0-禁用 1-启用
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;
}
