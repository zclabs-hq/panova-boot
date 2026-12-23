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
 * 打包下载任务的输入，保存在 sys_task.payload；处理器只打包其中仍属于该单据的附件
 *
 * @param locale 发起时的语言标签，逐个结果的原因按它翻译
 * @param files  提交时已校验的附件，按显示顺序
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
@Builder
public record SysFileZipPayloadDTO(String locale, List<Item> files) {

    /**
     * 一个待打包的附件
     *
     * @param fileId 文件 ID
     * @param name   提交时的文件名，附件已删除时用于显示结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    public record Item(Long fileId, String name) {
    }
}
