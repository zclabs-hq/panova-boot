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

package cn.zclabs.panova.common.core;

import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.TableSort;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.util.List;

/**
 * 已接入高级筛选的分页请求基类
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Getter
@Setter
public class FilterPageQuery extends PageQuery {

    @Serial
    private static final long serialVersionUID = -8209190700495025758L;

    /**
     * 客户端提交的高级筛选表达式
     */
    @Valid
    @Schema(title = "高级筛选表达式", description = "由筛选条件组成的服务端查询表达式。")
    private FilterExpression.Group filter;

    /**
     * 客户端提交、服务端校验后执行的排序条件
     */
    @Schema(title = "服务端排序", description = "由服务端执行的字段排序规则。")
    private List<@Valid TableSort> sorting;
}
