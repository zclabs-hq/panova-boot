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

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileObjectMetadataDTO;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileStorageConfigDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.nio.file.*;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

/**
 * 本地原件的路径、完整写入和不覆盖契约
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-02
 */
class LocalFileStorageTest {
    /** 隔离的临时持久化目录 */
    @TempDir
    Path directory;

    @Test
    void driverPlacesEachInstanceInItsOwnSubdirectory() throws Exception {
        var driver = new LocalFileStorageDriver(directory);
        try (var storage = driver.create("local", "测试本地", config(Map.of("directory", "tenant-a")))) {
            String key = storage.createKey("tenant/1/document");
            storage.write(key, new ByteArrayInputStream(new byte[]{1, 2, 3, 4}),
                new FileObjectMetadataDTO(4, "application/octet-stream", null));
            assertThat(Path.of(directory.toString(), "tenant-a", "tenant", "1", "document")).exists();
            try (var input = storage.read(key, 1, 2)) {
                assertThat(input.readNBytes(2)).containsExactly(2, 3);
            }
            storage.delete(key);
            storage.delete(key);
            assertThat(storage.head(key)).isEmpty();
        }
        try (var rootStorage = driver.create("root", "根目录", config(Map.of()))) {
            assertThat(rootStorage.provider()).isEqualTo(LocalFileStorageDriver.PROVIDER);
        }
    }

    @Test
    void driverRejectsDirectoriesOutsideTheConfiguredRoot() {
        var driver = new LocalFileStorageDriver(directory);
        for (String value : new String[]{"../outside", "/tmp/outside", "a/../outside", "a\\outside"}) {
            assertThatThrownBy(() -> driver.create("local", "本地", config(Map.of("directory", value))))
                .isInstanceOf(BizException.class);
        }
    }

    @Test
    void incompleteWriteLeavesNoObjectOrTemporaryFile() throws Exception {
        try (var storage = new LocalFileStorage("local", "测试本地", directory, null)) {
            assertThatThrownBy(
                () -> storage.write("file", new ByteArrayInputStream(new byte[]{1}), text(2))).isInstanceOf(
                IOException.class);
            try (var paths = Files.list(directory)) {
                assertThat(paths.toList()).isEmpty();
            }
        }
    }

    @Test
    void immutableObjectsCannotBeReplaced() throws Exception {
        try (var storage = new LocalFileStorage("local", "测试本地", directory, null)) {
            storage.write("file", new ByteArrayInputStream(new byte[]{1}), text(1));
            assertThatThrownBy(
                () -> storage.write("file", new ByteArrayInputStream(new byte[]{2}), text(1))).isInstanceOf(
                FileAlreadyExistsException.class);
            try (var input = storage.read("file", 0, 1)) {
                assertThat(input.read()).isEqualTo(1);
            }
        }
    }

    @Test
    void pathTraversalAndSymlinksAreRejected() throws Exception {
        try (var storage = new LocalFileStorage("local", "测试本地", directory, null)) {
            for (String key : new String[]{"../outside", "/outside", "a/../outside", "a\\outside", "a//b"}) {
                assertThatThrownBy(() -> storage.head(key)).isInstanceOf(IllegalArgumentException.class);
            }
            Path outside = Files.createTempDirectory("panova-file-outside-");
            try {
                Files.createSymbolicLink(Path.of(directory.toString(), "link"), outside);
                assertThatThrownBy(() -> storage.write("link/object", new ByteArrayInputStream(new byte[]{1}),
                    text(1))).isInstanceOf(IOException.class);
            } finally {
                Files.delete(outside);
            }
        }
    }

    /**
     * 构造纯文本对象的元数据
     *
     * @param size 声明的字节数
     * @return {@link FileObjectMetadataDTO} 不带下载响应头的元数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    private static FileObjectMetadataDTO text(long size) {
        return new FileObjectMetadataDTO(size, "text/plain", null);
    }

    private static FileStorageConfigDTO config(Map<String, String> values) {
        return new FileStorageConfigDTO(values);
    }
}
