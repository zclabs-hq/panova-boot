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
import lombok.Builder;

import java.util.List;
import java.util.Objects;

/**
 * 导入结果，任一行出错时整批数据都不写入
 *
 * @param written 成功写入记录数
 * @param errors  结构化错误明细，无错误时为空列表
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Builder
public record ImportResult(
    int written,
    List<ImportErrorDTO> errors
) {

    /**
     * 将错误明细保存为不可变列表
     */
    public ImportResult {
        errors = List.copyOf(Objects.requireNonNullElseGet(errors, List::of));
    }

    /**
     * 构造全部写入成功的导入结果
     *
     * @param written 写入记录数
     * @return {@link ImportResult} 成功结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static ImportResult ok(int written) {
        return new ImportResult(written, List.of());
    }

    /**
     * 构造包含错误明细且未写入数据的导入结果
     *
     * @param errors 错误明细列表
     * @return {@link ImportResult} 失败结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static ImportResult ofErrors(List<ImportErrorDTO> errors) {
        return new ImportResult(0, List.copyOf(Objects.requireNonNullElseGet(errors, List::of)));
    }
}
