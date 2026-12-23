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

package cn.zclabs.panova.modules.system.api.imports.spi;

import java.io.InputStream;

/**
 * 导入任务中已通过校验的单个源文件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
public interface ImportSourceFile {

    /**
     * 已落盘的文件记录 ID
     *
     * @return {@link Long} 文件 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    Long fileId();

    /**
     * 上传时的原始文件名
     *
     * @return {@link String} 原始文件名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    String originalName();

    /**
     * 小写文件扩展名，不含点号
     *
     * @return {@link String} 小写扩展名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    String extension();

    /**
     * 文件实际字节数
     *
     * @return {@code long} 文件大小
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    long sizeBytes();

    /**
     * 打开文件读取流，调用方须负责关闭
     *
     * @return {@link InputStream} 原件输入流
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    InputStream openStream();
}
