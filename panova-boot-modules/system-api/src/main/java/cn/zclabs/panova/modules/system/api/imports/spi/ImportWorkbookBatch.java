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

package cn.zclabs.panova.modules.system.api.imports.spi;

import cn.zclabs.panova.modules.system.api.imports.dto.ImportErrorDTO;

import java.util.List;
import java.util.Objects;

/**
 * 一批工作表数据及其校验结果
 *
 * @param <R>    导入行数据类型
 * @param rows   解析通过的数据行列表
 * @param errors 收集到的格式、表头或行级校验错误列表
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
public record ImportWorkbookBatch<R>(
    List<R> rows,
    List<ImportErrorDTO> errors
) {

    /**
     * 保存数据行和错误明细的不可变副本
     *
     * @param rows   解析通过的数据行列表
     * @param errors 收集到的错误列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public ImportWorkbookBatch {
        rows = List.copyOf(Objects.requireNonNullElseGet(rows, List::of));
        errors = List.copyOf(Objects.requireNonNullElseGet(errors, List::of));
    }
}
