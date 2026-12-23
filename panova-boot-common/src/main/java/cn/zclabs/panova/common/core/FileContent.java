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

package cn.zclabs.panova.common.core;

import java.io.IOException;
import java.io.InputStream;

/**
 * 交给接口写出的一份文件内容：名称、类型、读取范围和输入流，写出方用完后关闭
 * <p>
 * 只描述要写出什么，不负责读取原件；读取范围由提供方按请求的 Range 算好，完整写出时 offset 为 0、length 等于 size
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
public interface FileContent extends AutoCloseable {

    /**
     * 输入流，从 offset 处开始，至少还能读出 length 个字节
     *
     * @return {@link InputStream} 文件内容流
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    InputStream stream();

    /**
     * 下载时使用的文件名
     *
     * @return {@link String} 文件名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    String name();

    /**
     * 内容类型
     *
     * @return {@link String} MIME 类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    String mimeType();

    /**
     * 完整文件的大小
     *
     * @return {@code long} 字节数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    long size();

    /**
     * 本次写出的起始字节
     *
     * @return {@code long} 起始位置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    long offset();

    /**
     * 本次写出的字节数
     *
     * @return {@code long} 字节数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    long length();

    /**
     * 是否只写出文件的一部分，对应 206 响应
     *
     * @return {@code boolean} 是否为部分内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    boolean partial();

    /**
     * 关闭输入流
     *
     * @throws IOException 关闭失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    @Override
    void close() throws IOException;
}
