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

import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.util.FlagUtils;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 字典创建请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@Setter
@Schema(title = "字典创建请求", description = "用于提交字典的创建信息。")
public class SysDictCreateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -8650140162487939885L;

    /**
     * 字典名称
     */
    @NotBlank(message = "{system.dict.validation.name.required}")
    @Schema(title = "字典名称", description = "用于展示和识别字典的名称。", example = "用户性别")
    private String name;

    /**
     * 字典编码（小写下划线，全局唯一）
     */
    @NotBlank(message = "{system.dict.validation.code.required}")
    @Pattern(regexp = "^[a-z][a-z0-9_]{0,63}$", message = "{system.dict.validation.code.pattern}")
    @Schema(title = "字典编码", description = "字典编码，小写下划线在系统内保持唯一，用于稳定识别对应业务对象。", example = "user_gender")
    private String code;

    /**
     * 描述
     */
    @Schema(title = "字典描述", description = "对字典用途和取值范围的补充说明。", example = "用户性别枚举")
    private String description;

    /**
     * 排序值
     */
    @Schema(title = "排序值", description = "控制同级数据的展示顺序，数值越小越靠前；不填时按同类字典的最大排序自动取下一个值。", example = "10")
    private Integer sort;

    /**
     * 状态：0-禁用 1-启用
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status = CommonStatus.ENABLED.getCode();

    /**
     * 是否系统内置：0-否 1-是
     */
    @Schema(title = "是否系统内置", description = "是否系统内置：0 表示否，1 表示是。", example = "0")
    private Integer builtin = FlagUtils.toValue(false);
}
