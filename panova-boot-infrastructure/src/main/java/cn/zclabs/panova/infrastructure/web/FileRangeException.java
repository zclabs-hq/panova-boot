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

package cn.zclabs.panova.infrastructure.web;

import lombok.Getter;

import java.io.Serial;

/**
 * 原件存在，但请求的字节范围无效
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
public class FileRangeException extends RuntimeException {
    /**
     * 异常序列化版本
     */
    @Serial
    private static final long serialVersionUID = 6642622648474412997L;

    /**
     * 原件实际大小，用于 416 响应
     */
    @Getter
    private final long size;

    /**
     * 保留原件大小，不记录用户提交的完整 Range 文本
     *
     * @param size 原件实际大小
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public FileRangeException(long size) {
        super("请求的文件范围无效");
        this.size = size;
    }

}
