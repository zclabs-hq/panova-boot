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

package cn.zclabs.panova.modules.system.infrastructure.file;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.plugins.file.storage.api.FileStorage;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileObjectMetadataDTO;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 检查存储能否完成写入、读取元数据和删除，用于保存配置前测试连接
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
public final class FileStorageProbe {

    /**
     * 测试文件所在目录
     */
    private static final String PROBE_DIRECTORY = "panova-probe";

    /**
     * 测试文件内容
     */
    private static final byte[] PROBE_CONTENT = "panova storage probe".getBytes(StandardCharsets.UTF_8);

    /**
     * 测试文件内容类型
     */
    private static final String PROBE_CONTENT_TYPE = "text/plain";

    private FileStorageProbe() {
    }

    /**
     * 写入一个临时文件，确认能读到元数据后删除；无论检查是否通过都会尝试删除
     *
     * @param storage 待测试的存储
     * @throws IOException 写入、读取或删除失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public static void check(FileStorage storage) throws IOException {
        // 1. 在测试目录下用随机文件名写入，避免与已有对象冲突
        String key = storage.createKey("%s/%s.txt".formatted(PROBE_DIRECTORY, UuidUtils.compactUuid()));
        storage.write(key, new ByteArrayInputStream(PROBE_CONTENT),
            new FileObjectMetadataDTO(PROBE_CONTENT.length, PROBE_CONTENT_TYPE, null));
        try {
            // 2. 写入成功但读不到元数据，说明存储不可读
            if (storage.head(key).isEmpty()) {
                throw BizException.i18n("file.storage.test.unreadable");
            }
        } finally {
            // 3. 删除测试文件
            storage.delete(key);
        }
    }
}
