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

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 方案 B 字段级权限分组视图，三组互斥、去重且顺序稳定
 *
 * @param editable 当前用户可编辑的字段键列表
 * @param readOnly 当前用户只读的字段键列表
 * @param hidden   当前用户隐藏的字段键列表
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Builder
@Schema(title = "表格字段权限分组", description = "按可编辑、只读和隐藏分组返回当前用户的生效受控字段键。")
public record SysTableFieldPermissionsVO(
    @Schema(title = "可编辑字段键") List<String> editable,
    @Schema(title = "只读字段键") List<String> readOnly,
    @Schema(title = "隐藏字段键") List<String> hidden
) implements Serializable {

    @Serial
    private static final long serialVersionUID = 2947105836412890541L;

    /**
     * 无受控字段时返回包含三个空列表的分组对象
     *
     * @return {@link SysTableFieldPermissionsVO} 空字段权限分组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public static SysTableFieldPermissionsVO empty() {
        return new SysTableFieldPermissionsVO(List.of(), List.of(), List.of());
    }
}
