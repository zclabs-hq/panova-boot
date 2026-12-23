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

package cn.zclabs.panova.modules.system.controller.vo.dict;

import cn.zclabs.panova.common.core.BaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 字典响应对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@Setter
@SuperBuilder
@Schema(title = "数据字典", description = "数据字典的名称、编码、状态和排序信息。")
public class SysDictVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = -8234917560284937510L;

    /**
     * 字典名称
     */
    @Schema(title = "字典名称", description = "用于展示和识别字典的名称。", example = "用户性别")
    private String name;

    /**
     * 字典编码
     */
    @Schema(title = "字典编码", description = "用于识别字典的业务编码。", example = "user_gender")
    private String code;

    /**
     * 描述
     */
    @Schema(title = "字典描述", description = "对字典用途和取值范围的补充说明。", example = "系统用户性别字典")
    private String description;

    /**
     * 是否系统内置：0-否 1-是
     */
    @Schema(title = "是否系统内置", description = "是否系统内置：0 表示否，1 表示是。", example = "0")
    private Integer builtin;

    /**
     * 排序值
     */
    @Schema(title = "排序值", description = "控制同级数据的展示顺序，数值越小越靠前。", example = "1")
    private Integer sort;

    /**
     * 状态：0-禁用 1-启用
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;

    /**
     * 归属租户 ID：空表示平台字典，前端据此在租户工作区隐藏平台字典的编辑入口
     */
    @Schema(title = "归属租户 ID", description = "归属租户 ID；为空时表示平台字典，租户工作区只读。", example = "1925334124419710977")
    private Long tenantId;

}
