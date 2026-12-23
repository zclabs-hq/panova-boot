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

package cn.zclabs.panova.modules.system.controller.vo.file;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.util.List;

/**
 * 单据文件弹框打开时需要的选项：附件类型和上传、打包上限
 *
 * @param categories   该业务声明的附件类型，按声明顺序；没有声明时为空
 * @param maxSizeMb    单个文件大小上限，单位 MiB
 * @param maxFiles     一次最多上传的文件数
 * @param zipMaxFiles  一次最多打包的文件数
 * @param zipMaxSizeMb 打包的文件总大小上限，单位 MiB
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
@Builder
@Schema(title = "单据文件弹框选项", description = "附件类型和上传、打包上限。")
public record SysFileOptionsVO(
    List<Category> categories,
    int maxSizeMb,
    int maxFiles,
    int zipMaxFiles,
    int zipMaxSizeMb
) {

    /**
     * 一个附件类型
     *
     * @param name        枚举名，上传时回传
     * @param displayName 按当前语言翻译的名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    @Builder
    @Schema(name = "SysFileOptionsVO.Category")
    public record Category(String name, String displayName) {
    }
}
