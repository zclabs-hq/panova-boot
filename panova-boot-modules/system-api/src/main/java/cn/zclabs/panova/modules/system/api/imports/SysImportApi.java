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

package cn.zclabs.panova.modules.system.api.imports;

import cn.zclabs.panova.modules.system.api.imports.dto.ImportSubmitCommandDTO;
import cn.zclabs.panova.modules.system.api.imports.dto.ImportUploadDTO;

import java.io.InputStream;
import java.util.List;

/**
 * 跨模块提交导入任务的统一接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-19
 */
public interface SysImportApi {

    /**
     * 提交多文件导入任务前，校验模板、用途、权限、文件格式和签名，并检查并发上限
     *
     * @param command 导入提交指令
     * @param files   上传文件列表
     * @return {@link Long} 导入任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    Long submit(ImportSubmitCommandDTO command, List<ImportUploadDTO> files);

    /**
     * 提交单文件导入任务
     *
     * @param command  导入提交指令
     * @param fileName 原始文件名
     * @param size     文件大小（字节）
     * @param input    文件输入流
     * @return {@link Long} 导入任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    default Long submit(ImportSubmitCommandDTO command, String fileName, long size, InputStream input) {
        return submit(command, List.of(new ImportUploadDTO(fileName, size, input)));
    }
}
