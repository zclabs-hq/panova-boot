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

import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.TableSort;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 用户视图的筛选与排序配置，以 JSON 保存
 * 基础视图使用扁平 AND 条件，高级视图使用完整条件树
 *
 * @param visibleFieldKeys 基础视图显示字段及顺序；高级视图为空
 * @param filter           已应用的筛选表达式
 * @param sorting          已应用的服务端排序
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-20
 */
@Builder
@Schema(title = "个人表格视图快照", description = "个人视图保存的筛选条件、排序规则和展示设置。")
public record SysUserTableViewConfigDTO(
    @Size(max = 50, message = "{system.table-view.validation.basic-fields.max}")
    @Schema(title = "基础筛选显示字段及顺序", description = "基础筛选栏显示的字段标识，列表顺序即展示顺序。") List<@Size(max = 64) String> visibleFieldKeys,
    @Valid
    @Schema(title = "已应用的筛选表达式", description = "保存视图时已经应用的筛选表达式。") FilterExpression.Group filter,
    @Size(max = 10, message = "{system.table-view.validation.server-sorts.max}")
    @Schema(title = "已应用的服务端排序", description = "保存视图时已经应用的服务端排序规则。") List<@Valid TableSort> sorting) implements Serializable {

    @Serial
    private static final long serialVersionUID = -7614816272065625990L;

}
