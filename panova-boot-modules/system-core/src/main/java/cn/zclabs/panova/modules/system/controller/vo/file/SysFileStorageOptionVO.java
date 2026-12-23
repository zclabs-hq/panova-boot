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
 * 文件筛选和分享使用的存储信息，不含路径、地址或凭据
 *
 * @param code            存储配置的唯一标识
 * @param name            显示名称
 * @param provider        存储驱动标识
 * @param enabled         是否可接收新上传；停用的存储仍可读取已有文件
 * @param supportsSharing 当前存储是否支持生成分享链接
 * @param maxShareSeconds 当前工作区上传规则和存储驱动共同允许的分享秒数上限
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
public record SysFileStorageOptionVO(String code, String name, String provider, boolean enabled,
                                     boolean supportsSharing, long maxShareSeconds) {
}
