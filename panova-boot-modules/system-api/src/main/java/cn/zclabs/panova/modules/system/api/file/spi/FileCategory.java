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

package cn.zclabs.panova.modules.system.api.file.spi;

/**
 * 业务模块声明的附件用途枚举，通过 {@link FileBusinessType#withCategories(Class)} 登记
 * 枚举名保存到 sys_file.category，最长 32 个字符；显示词条由 {@link FileBusinessType#categoryNameKey(FileCategory)} 生成
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
public interface FileCategory {

    /**
     * 枚举名，作为附件类型的保存值和提交值
     *
     * @return {@link String} 枚举名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    String name();
}
