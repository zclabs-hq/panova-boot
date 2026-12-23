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

package cn.zclabs.panova.modules.system.api.exports;

import cn.zclabs.panova.modules.system.api.exports.dto.ExportDataCommandDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportFileCommandDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportTaskCommandDTO;
import cn.zclabs.panova.modules.system.api.exports.spi.Exporter;
import cn.zclabs.panova.modules.system.api.file.dto.FileContentDTO;

/**
 * 按当前工作区的生效导出模板生成文件，业务接口校验权限后调用并传入自己的数据实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-26
 */
public interface SysExportApi {

    /**
     * 单条预览，不存档
     *
     * @param exporter 业务的导出器
     * @param command  模板编码、格式、记录和生成选项
     * @return {@link FileContentDTO} 生成的文件，由调用方关闭
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    FileContentDTO preview(Exporter<?> exporter, ExportFileCommandDTO command);

    /**
     * 提交批量单据导出任务
     *
     * @param exporter 业务的导出器
     * @param command  范围、模板编码、语言、格式和输出方式
     * @return {@link Long} 任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    Long submit(Exporter<?> exporter, ExportTaskCommandDTO command);

    /**
     * 按指定的数据模板导出列表，调用方可选择模板中的列并调整列顺序
     *
     * @param exporter 业务的导出器
     * @param command  数据导出命令
     * @return {@link Long} 任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    Long submitDatasetTask(Exporter<?> exporter, ExportDataCommandDTO command);
}
