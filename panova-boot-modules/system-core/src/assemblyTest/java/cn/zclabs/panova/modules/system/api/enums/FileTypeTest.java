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

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 文件分类按 MIME 判断，系统设置新增扩展名后无需修改代码
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-16
 */
class FileTypeTest {

    @ParameterizedTest
    @MethodSource("categories")
    void categorizesByMimeSoConfiguredExtensionsNeedNoCodeChange(String mime, String expectedCategory) {
        assertThat(FileType.ofMime(mime).getCode()).isEqualTo(expectedCategory);
    }

    static Stream<Arguments> categories() {
        return Stream.of(
            Arguments.of("image/svg+xml", FileType.IMAGE.getCode()),
            Arguments.of("video/mp4", FileType.VIDEO.getCode()),
            Arguments.of("audio/x-wav", FileType.AUDIO.getCode()),
            Arguments.of("text/csv", FileType.DOCUMENT.getCode()),
            Arguments.of("application/pdf", FileType.DOCUMENT.getCode()),
            Arguments.of("application/msword", FileType.DOCUMENT.getCode()),
            Arguments.of("application/vnd.ms-powerpoint", FileType.DOCUMENT.getCode()),
            Arguments.of("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                FileType.DOCUMENT.getCode()),
            Arguments.of("application/vnd.oasis.opendocument.text", FileType.DOCUMENT.getCode()),
            Arguments.of("application/zip", FileType.ARCHIVE.getCode()),
            Arguments.of("application/gzip", FileType.ARCHIVE.getCode()),
            Arguments.of("application/x-7z-compressed", FileType.ARCHIVE.getCode()),
            Arguments.of("application/x-rar-compressed", FileType.ARCHIVE.getCode()),
            Arguments.of("application/x-tar", FileType.ARCHIVE.getCode()),
            Arguments.of("application/octet-stream", FileType.OTHER.getCode())
        );
    }
}
