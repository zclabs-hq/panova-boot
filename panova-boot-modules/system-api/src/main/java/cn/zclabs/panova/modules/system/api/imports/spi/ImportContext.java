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

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 导入任务的执行上下文，提供发起人信息、模板配置、源文件流和整批写入方法
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
public interface ImportContext {

    /**
     * 当前后台任务 ID
     *
     * @return {@link Long} 任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    Long taskId();

    /**
     * 所属租户 ID，平台工作区可为空
     *
     * @return {@link Long} 租户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    Long tenantId();

    /**
     * 发起导入的用户 ID
     *
     * @return {@link Long} 用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    Long operatorId();

    /**
     * 发起人的语言环境，用于翻译失败原因
     *
     * @return {@link Locale} 语言环境
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    Locale locale();

    /**
     * 使用的导入模板 ID
     *
     * @return {@link Long} 模板 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    Long templateId();

    /**
     * 本次导入所选用途编码
     *
     * @return {@link String} 用途编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    String purpose();

    /**
     * 模板配置的表头行号，从 1 开始
     *
     * @return {@code int} 表头行号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    int headerRow();

    /**
     * 本批所有文件合计可导入的数据行数，未设上限时为空
     *
     * @return {@link Integer} 单次导入的行数上限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    Integer maxRows();

    /**
     * 已通过文件校验、等待解析的源文件
     *
     * @return {@link List} 源文件集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    List<ImportSourceFile> files();

    /**
     * 按单据导入时的目标单据 ID，列表导入时为空
     *
     * @return {@link Long} 单据 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    Long businessId();

    /**
     * 由后端校验并取得的业务单号，可为空
     *
     * @return {@link String} 业务单号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    String businessNo();

    /**
     * 提交导入时填写的备注，可为空
     *
     * @return {@link String} 备注文字
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    String remark();

    /**
     * 扩展参数，可为空映射
     *
     * @return {@link Map} 扩展参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    Map<String, Object> extra();

    /**
     * 在平台事务内原子写入整批数据，写入前复核发起人权限，操作日志自动带上任务 ID
     *
     * @param action 在同一事务中写入整批数据的回调
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    void writeAtomically(Runnable action);
}
