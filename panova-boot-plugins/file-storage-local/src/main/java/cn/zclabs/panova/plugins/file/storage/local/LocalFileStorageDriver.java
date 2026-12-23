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

package cn.zclabs.panova.plugins.file.storage.local;

import cn.zclabs.panova.plugins.file.storage.api.FileStorage;
import cn.zclabs.panova.plugins.file.storage.api.FileStorageDriver;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileStorageConfigDTO;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileStorageFieldDTO;
import cn.zclabs.panova.plugins.file.storage.api.enums.FileStorageFieldType;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;

/**
 * 本地目录驱动；实例只填写插件根目录下的相对子目录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
public class LocalFileStorageDriver implements FileStorageDriver {

    /**
     * 驱动标识
     */
    public static final String PROVIDER = "local";

    /**
     * 相对子目录配置键
     */
    static final String DIRECTORY = "directory";

    /**
     * 插件根目录
     */
    private final Path rootPath;

    /**
     * 按 YAML 根目录创建驱动
     *
     * @param rootPath 插件根目录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public LocalFileStorageDriver(Path rootPath) {
        this.rootPath = rootPath;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    @Override
    public String provider() {
        return PROVIDER;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    @Override
    public List<FileStorageFieldDTO> fields() {
        return List.of(FileStorageFieldDTO.of(DIRECTORY, FileStorageFieldType.TEXT, false, null));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    @Override
    public FileStorage create(String code, String name, FileStorageConfigDTO config) {
        String directory = config.text(DIRECTORY);
        try {
            return new LocalFileStorage(code, name, rootPath, directory);
        } catch (IllegalArgumentException ex) {
            throw FileStorageConfigDTO.invalid(DIRECTORY);
        } catch (IOException ex) {
            throw new UncheckedIOException("本地存储目录不可用", ex);
        }
    }
}
