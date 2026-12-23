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

import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * 供各业务模块读取和校验导入表格的接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
public interface ImportWorkbookReader {

    /**
     * 读取导入上下文中的全部表格文件，执行表头校验、行数上限检查、Bean 校验与业务行校验
     *
     * @param <R>          行数据类型
     * @param ctx          导入执行上下文
     * @param rowType      行映射 DTO 类型
     * @param progress     任务进度回调
     * @param rowValidator 单行业务校验回调，失败时向第二个参数写入本地化错误原因
     * @return {@link ImportWorkbookBatch} 读取结果与错误集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    <R> ImportWorkbookBatch<R> read(
        ImportContext ctx,
        Class<R> rowType,
        TaskProgress progress,
        BiConsumer<R, Consumer<String>> rowValidator
    );

    /**
     * 读取文件，不额外校验业务规则
     *
     * @param <R>      行数据类型
     * @param ctx      导入执行上下文
     * @param rowType  行映射 DTO 类型
     * @param progress 任务进度回调
     * @return {@link ImportWorkbookBatch} 读取结果与错误集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    default <R> ImportWorkbookBatch<R> read(ImportContext ctx, Class<R> rowType, TaskProgress progress) {
        return read(ctx, rowType, progress, (row, reject) -> {
        });
    }
}
