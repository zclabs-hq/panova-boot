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

package cn.zclabs.panova.modules.system.api.file.dto;

import cn.zclabs.panova.common.core.FileContent;
import lombok.Builder;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * 原件内容流及读取范围，调用方用完后须关闭，可直接交给 {@code FileResponseWriter.writeAndClose} 写出
 *
 * @param stream   调用方必须关闭的原件流
 * @param name     原始文件名
 * @param mimeType 校验后的内容类型
 * @param size     完整原件大小
 * @param offset   本次起始字节
 * @param length   最多读取的字节数
 * @param partial  是否为部分内容响应
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
@Builder
public record FileContentDTO(
    InputStream stream,
    String name,
    String mimeType,
    long size,
    long offset,
    long length,
    boolean partial
) implements FileContent {

    /**
     * 将内存中已经生成的文件包装成完整原件，由字节数组确定响应长度
     *
     * @param name     文件名
     * @param mimeType 文件的 MIME 类型
     * @param bytes    完整文件内容
     * @return {@link FileContentDTO} 可直接交给文件响应工具的原件流
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public static FileContentDTO ofBytes(String name, String mimeType, byte[] bytes) {
        return FileContentDTO.builder()
            .name(name).mimeType(mimeType)
            .stream(new ByteArrayInputStream(bytes))
            .size(bytes.length)
            .length(bytes.length)
            .build();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    @Override
    public void close() throws IOException {
        stream.close();
    }
}
