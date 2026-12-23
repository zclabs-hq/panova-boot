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

/**
 * 当前授权范围内的有效文件统计
 *
 * @param fileType    分类代码
 * @param storageCode 存储实例标识
 * @param count       有效原件数量
 * @param sizeBytes   原件总字节数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
public record SysFileOverviewVO(String fileType, String storageCode, long count, long sizeBytes) {
}
