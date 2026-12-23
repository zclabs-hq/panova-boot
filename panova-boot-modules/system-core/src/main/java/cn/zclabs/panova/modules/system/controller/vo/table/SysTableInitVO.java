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

package cn.zclabs.panova.modules.system.controller.vo.table;

import cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterInitVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserTableLayoutVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 表格统一初始化响应
 *
 * @param layout           当前用户在当前工作区的单表列布局，从未保存时为 {@code null}
 * @param filter           筛选字段与个人视图，未登记筛选能力时为 {@code null}
 * @param fieldPermissions 方案 B 字段权限分组，三个数组始终存在
 * @param customFields     当前租户已启用且当前用户可见的自定义字段定义列表
 * @param createRestricted 是否因存在不可写的必填字段而限制新增（不暴露隐藏字段名称）
 * @param importRestricted 是否因必填字段不可写或导入模板不支持填写而限制导入（不暴露隐藏字段名称）
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Builder
@Schema(title = "表格初始化结果", description = "一次返回当前工作区下的列布局、筛选配置、字段权限分组及可见自定义字段。")
public record SysTableInitVO(
    @Schema(title = "个人列布局") SysUserTableLayoutVO layout,
    @Schema(title = "筛选字段与视图") SysTableFilterInitVO filter,
    @Schema(title = "字段权限分组") SysTableFieldPermissionsVO fieldPermissions,
    @Schema(title = "可见自定义字段") List<SysTableCustomFieldVO> customFields,
    @Schema(title = "新增是否受限") boolean createRestricted,
    @Schema(title = "导入是否受限") boolean importRestricted
) implements Serializable {

    @Serial
    private static final long serialVersionUID = 8391047261538294017L;
}
