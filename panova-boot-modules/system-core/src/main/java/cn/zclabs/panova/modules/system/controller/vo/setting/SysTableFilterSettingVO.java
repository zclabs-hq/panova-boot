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

package cn.zclabs.panova.modules.system.controller.vo.setting;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 高级筛选策略结果
 *
 * @param maxViewsPerTable 单个用户在同一访问范围和表格下允许保存的视图数量
 * @param maxRules         单次查询允许的最大规则数量
 * @param maxDepth         筛选分组允许的最大嵌套层数
 * @param maxSorts         单次查询允许的最大排序字段数
 * @param maxMultiValues   单条多值规则允许的最大值数量
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Schema(title = "高级筛选策略结果", description = "接口返回的高级筛选策略。")
public record SysTableFilterSettingVO(
    int maxViewsPerTable,
    int maxRules,
    int maxDepth,
    int maxSorts,
    int maxMultiValues) implements Serializable {

    @Serial
    private static final long serialVersionUID = -4166807718616152883L;

}
