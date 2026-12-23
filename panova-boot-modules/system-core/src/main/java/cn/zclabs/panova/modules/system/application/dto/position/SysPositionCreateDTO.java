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

package cn.zclabs.panova.modules.system.application.dto.position;

import cn.zclabs.panova.common.enums.CommonStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 岗位创建请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@Schema(title = "岗位创建请求", description = "用于提交岗位的创建信息。")
public class SysPositionCreateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 8168588964872986585L;

    /**
     * 岗位名称
     */
    @NotBlank(message = "{system.position.validation.name.required}")
    @Schema(title = "岗位名称", description = "用于展示和识别岗位的名称。", example = "总经理")
    private String name;

    /**
     * 岗位编码，全局唯一
     */
    @NotBlank(message = "{system.position.validation.code.required}")
    @Schema(title = "岗位编码", description = "岗位编码在系统内保持唯一，用于稳定识别对应业务对象。", example = "CEO")
    private String code;

    /**
     * 岗位简称
     */
    @Schema(title = "岗位简称", description = "岗位在空间有限的界面中使用的简称。", example = "总经")
    private String abbr;

    /**
     * 描述
     */
    @Schema(title = "描述", description = "对当前对象用途或含义的补充说明。", example = "公司最高管理岗位")
    private String description;

    /**
     * 排序值
     */
    @Schema(title = "排序值", description = "控制同级数据的展示顺序，数值越小越靠前。", example = "0")
    private Integer sort = 0;

    /**
     * 状态：0-禁用 1-启用
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status = CommonStatus.ENABLED.getCode();
}
