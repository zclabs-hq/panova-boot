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

import java.util.List;

/**
 * 业务导入器，每个业务模块和业务类型的组合只能注册一个实现
 * <p>
 * 导入器声明支持的用途，读取并校验本批文件，全部通过后调用 {@link ImportContext#writeAtomically(Runnable)} 写入
 * 写入前系统会复核发起人的权限，写入时关联任务日志，发生异常时整批回滚
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-19
 */
public interface Importer {

    /**
     * 所属业务模块编码
     *
     * @return {@link String} 业务模块编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    String businessModule();

    /**
     * 所属业务类型编码
     *
     * @return {@link String} 业务类型编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    String businessType();

    /**
     * 执行导入所需的统一权限标识
     *
     * @return {@link String} 权限码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    String importPermission();

    /**
     * 声明当前业务支持的导入用途列表
     *
     * @return {@link List} 导入用途清单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    List<ImportPurpose> purposes();

    /**
     * 支持单据导入的实现须按写权限查询目标单据，单据不存在或无权访问时抛出业务异常
     *
     * @param businessId 单据 ID
     * @return {@link String} 单据编号，默认实现返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    default String lookupRecord(Long businessId) {
        return null;
    }

    /**
     * 校验全部上传文件，通过后调用 {@link ImportContext#writeAtomically(Runnable)} 一次写入整批数据
     *
     * @param ctx      导入上下文
     * @param progress 任务进度与心跳回调
     * @return {@link ImportResult} 写入的记录数和错误明细
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    ImportResult handle(ImportContext ctx, TaskProgress progress);
}
