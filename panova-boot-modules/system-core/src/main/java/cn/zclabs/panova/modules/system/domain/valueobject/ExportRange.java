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

package cn.zclabs.panova.modules.system.domain.valueobject;

import cn.zclabs.panova.common.exception.BizException;

import java.util.List;
import java.util.Map;
import java.util.function.ToLongFunction;

/**
 * Excel 列表和单据导出共用的取数范围
 *
 * @param recordIds 勾选的记录 ID，按筛选导出时为 {@code null}
 * @param query     筛选和排序条件，按勾选记录导出时为 {@code null}
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-26
 */
public record ExportRange(List<Long> recordIds, Map<String, Object> query) {

    /**
     * 校验取数方式，勾选的记录按提交顺序去重
     *
     * @param recordIds 提交的记录 ID
     * @param query     筛选和排序条件
     * @throws BizException 同时提交两种范围或两种都未提交时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    public ExportRange {
        if ((recordIds == null) == (query == null)) {
            throw BizException.i18n("export.range.invalid");
        }
        if (recordIds != null) {
            recordIds = recordIds.stream().distinct().toList();
        }
    }

    /**
     * 校验导出范围并返回预计行数
     *
     * @param countByQuery 按当前访问权限统计筛选结果的函数
     * @param maxRows      导出行数上限
     * @return {@code long} 去重后的勾选记录数或筛选结果数
     * @throws BizException 范围为空、超出上限或包含无效 ID 时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    public long countWithinLimit(ToLongFunction<Map<String, Object>> countByQuery, int maxRows) {
        long count = recordIds == null ? countByQuery.applyAsLong(query) : recordIds.size();
        if (count == 0 || count > maxRows || (recordIds != null && recordIds.stream().anyMatch(id -> id == null || id <= 0))) {
            throw BizException.i18n("export.range.invalid");
        }
        return count;
    }
}
