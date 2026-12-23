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

package cn.zclabs.panova.plugins.log.storage.api.dto;

import cn.zclabs.panova.common.core.PageQuery;

import java.io.Serial;
import java.io.Serializable;

/**
 * 数据变更存储查询；{@code common} 不能为 null；可选筛选字段空则忽略，均为精确匹配
 *
 * @param common    公共条件，对象不能为 null
 * @param page      业务侧分页，页码从 1 计；为 null 时按 {@code new PageQuery()} 默认分页
 * @param tableName 物理表名，精确匹配；空则忽略
 * @param rowId     主键文本，精确匹配；空则忽略
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
public record LogDataChangeStorageQueryDTO(
    LogQueryFilterDTO common,
    PageQuery page,
    String tableName,
    String rowId) implements Serializable {

    @Serial
    private static final long serialVersionUID = -6346369224177282573L;

}
