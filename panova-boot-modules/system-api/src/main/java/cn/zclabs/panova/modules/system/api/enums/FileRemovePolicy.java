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

package cn.zclabs.panova.modules.system.api.enums;

import cn.zclabs.panova.modules.system.api.file.spi.FileBusinessType;

/**
 * 业务记录删除后附件的处理方式，由业务模块在 {@link FileBusinessType} 常量上声明
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-30
 */
public enum FileRemovePolicy {

    /**
     * 保留附件，业务记录删除后仍可在文件管理中查看
     */
    KEEP,

    /**
     * 在业务删除的同一事务中逻辑删除附件，原件由清理任务物理删除
     */
    REMOVE
}
