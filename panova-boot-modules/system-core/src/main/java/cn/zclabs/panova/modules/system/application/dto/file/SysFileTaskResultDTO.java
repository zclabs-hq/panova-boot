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

package cn.zclabs.panova.modules.system.application.dto.file;

import lombok.Builder;

import java.util.List;

/**
 * 附件上传和打包下载任务的逐个文件结果，保存在 sys_task.result，任务面板据此逐个显示
 *
 * @param files 逐个文件的结果，按批内序号排列
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
@Builder
public record SysFileTaskResultDTO(List<File> files) {

    /**
     * 一个文件的结果
     *
     * @param index  批内序号
     * @param name   原始文件名
     * @param fileId 上传时为登记后的文件 ID，打包时为被打包的附件 ID；失败时为空
     * @param reason 失败原因，按发起时的语言显示；成功时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    public record File(int index, String name, Long fileId, String reason) {
    }
}
