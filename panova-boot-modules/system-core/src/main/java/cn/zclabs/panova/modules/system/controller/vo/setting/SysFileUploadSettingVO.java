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

package cn.zclabs.panova.modules.system.controller.vo.setting;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 文件上传规则结果
 *
 * @param allowedExtensions 允许上传的扩展名，小写且不带点
 * @param maxSizeMb         单个文件大小上限，单位 MiB
 * @param maxShareDays      分享链接的最长有效天数
 * @param thumbnailEnabled  是否为图片生成缩略图
 * @param zipMaxFiles       打包下载一次最多包含的文件数
 * @param zipMaxSizeMb      打包下载的文件总大小上限，单位 MiB
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-08
 */
@Schema(title = "文件上传规则结果", description = "接口返回的文件上传规则。")
public record SysFileUploadSettingVO(
    List<String> allowedExtensions,
    int maxSizeMb,
    int maxShareDays,
    boolean thumbnailEnabled,
    int zipMaxFiles,
    int zipMaxSizeMb) implements Serializable {

    @Serial
    private static final long serialVersionUID = 5207447312586140736L;

}
