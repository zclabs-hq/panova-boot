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

package cn.zclabs.panova.modules.system.application.dto.user.view;

import cn.zclabs.panova.common.filter.FilterViewType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.io.Serial;
import java.io.Serializable;

/**
 * 新建用户保存视图的请求
 *
 * @param tableKey    表格标识
 * @param name        视图名称
 * @param viewType    视图类型
 * @param viewConfig  筛选与排序快照
 * @param defaultFlag 是否设为默认视图
 * @param sort        视图展示顺序
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-20
 */
@Schema(title = "个人表格视图创建请求", description = "用于提交个人表格视图的创建信息。")
public record SysUserTableViewCreateDTO(
    @NotBlank(message = "{system.table-filter.validation.table-key.configure.required}")
    @Size(max = 128, message = "{system.table-filter.validation.table-key.max-length}")
    @Schema(title = "表格标识", description = "视图所属的表格标识。") String tableKey,
    @NotBlank(message = "{system.table-view.validation.name.required}")
    @Size(max = 64, message = "{system.table-view.validation.name.max-length}")
    @Schema(title = "视图名称", description = "用于展示和识别视图的名称。", example = "最近新增用户") String name,
    @NotNull(message = "{system.table-view.validation.type.required}")
    @Schema(title = "视图类型", description = "个人表格视图采用的类型。", example = "BASIC") FilterViewType viewType,
    @NotNull(message = "{system.table-view.validation.content.required}")
    @Valid
    @Schema(title = "筛选与排序快照", description = "保存个人视图时记录的筛选条件和排序规则快照。") SysUserTableViewConfigDTO viewConfig,
    @Schema(title = "默认视图标记", description = "默认视图标记：0 表示否，1 表示是。", example = "0") Integer defaultFlag,
    @Schema(title = "视图展示顺序", description = "控制个人视图的展示顺序，数值越小越靠前。", example = "0") Integer sort) implements Serializable {

    @Serial
    private static final long serialVersionUID = -8070162109572896717L;

}
