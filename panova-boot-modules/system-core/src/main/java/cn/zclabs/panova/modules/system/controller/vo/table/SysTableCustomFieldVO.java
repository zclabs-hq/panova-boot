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

import cn.zclabs.panova.modules.system.api.enums.CustomFieldType;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 表格初始化下发的可见自定义字段定义，不含管理端版本与审计字段
 *
 * @param fieldKey             字段原始键（不含 {@code ext.} 前缀）
 * @param label                展示名称
 * @param fieldType            字段类型
 * @param required             是否必填
 * @param showInTable          是否在表格展示
 * @param filterable           是否开放筛选
 * @param permissionControlled 是否开启字段权限控制
 * @param dictCode             字典编码
 * @param options              静态单选选项列表
 * @param sort                 排序值
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(title = "表格可见自定义字段", description = "当前租户已启用且当前用户可见的业务自定义字段定义。")
public record SysTableCustomFieldVO(
    @Schema(title = "字段键") String fieldKey,
    @Schema(title = "字段名称") String label,
    @Schema(title = "字段类型") CustomFieldType fieldType,
    @Schema(title = "是否必填") Boolean required,
    @Schema(title = "是否表格展示") Boolean showInTable,
    @Schema(title = "是否开放筛选") Boolean filterable,
    @Schema(title = "是否受字段权限控制") Boolean permissionControlled,
    @Schema(title = "字典编码") String dictCode,
    @Schema(title = "静态选项") List<String> options,
    @Schema(title = "排序") Integer sort
) implements Serializable {

    @Serial
    private static final long serialVersionUID = 7162938405127364912L;
}
