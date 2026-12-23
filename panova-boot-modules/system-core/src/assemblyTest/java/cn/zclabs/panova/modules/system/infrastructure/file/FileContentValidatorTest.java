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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 文件头常量与公共字符复用不改变已有类型识别范围
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-09
 */
class FileContentValidatorTest {
    @ParameterizedTest
    @MethodSource("recognizedHeaders")
    void recognizesKnownHeaders(String extension, byte[] header, String expectedMime) {
        assertThat(FileContentValidator.mime(header, extension)).isEqualTo(expectedMime);
    }

    static Stream<Arguments> recognizedHeaders() {
        return Stream.of(
            Arguments.of("png", HexFormat.of().parseHex("89504e470d0a1a0a"), "image/png"),
            Arguments.of("jpg", HexFormat.of().parseHex("ffd8ff"), "image/jpeg"),
            Arguments.of("gif", ascii("GIF89a"), "image/gif"),
            Arguments.of("webp", ascii("RIFF0000WEBP"), "image/webp"),
            Arguments.of("pdf", ascii("%PDF-1.7"), "application/pdf"),
            Arguments.of("zip", ascii("PK"), "application/zip"),
            Arguments.of("docx", ascii("PK"), "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Arguments.of("mp4", ascii("0000ftyp"), "video/mp4"),
            Arguments.of("mp3", ascii("ID3"), "audio/mpeg"),
            Arguments.of("mp3", HexFormat.of().parseHex("ffe0"), "audio/mpeg"),
            Arguments.of("wav", ascii("RIFF0000WAVE"), "audio/x-wav"),
            Arguments.of("txt", ascii("plain text"), "text/plain"),
            Arguments.of("csv", ascii("name,value\r\n"), "text/csv"),
            Arguments.of("xls", ascii("any"), "application/vnd.ms-excel"),
            Arguments.of("odt", ascii("any"), "application/vnd.oasis.opendocument.text"),
            Arguments.of("gz", HexFormat.of().parseHex("1f8b"), "application/gzip"),
            Arguments.of("bin", HexFormat.of().parseHex("000102"), "application/octet-stream")
        );
    }

    @ParameterizedTest
    @MethodSource("invalidHeaders")
    void rejectsShortHeadersAndWrongOffsets(String extension, byte[] header) {
        assertThatThrownBy(() -> FileContentValidator.mime(header, extension)).isInstanceOf(BizException.class);
    }

    static Stream<Arguments> invalidHeaders() {
        return Stream.of(
            Arguments.of("png", HexFormat.of().parseHex("89504e470d0a")),
            Arguments.of("jpg", HexFormat.of().parseHex("ffd8")),
            Arguments.of("jpg", HexFormat.of().parseHex("ffd800")),
            Arguments.of("webp", ascii("RIFF000WEBP")),
            Arguments.of("mp4", ascii("ftyp0000")),
            Arguments.of("mp3", HexFormat.of().parseHex("ff")),
            Arguments.of("mp3", HexFormat.of().parseHex("ffc0")),
            Arguments.of("txt", HexFormat.of().parseHex("610062"))
        );
    }

    @Test
    void fileNamesAndExtensionsKeepTheirExistingNormalization() {
        assertThat(FileContentValidator.name(" 报告.PDF ")).isEqualTo("报告.PDF");
        assertThat(FileContentValidator.extension("报告.PDF")).isEqualTo("pdf");
        assertThat(FileContentValidator.extension("报告")).isEmpty();
        assertThat(FileContentValidator.extension("报告.")).isEmpty();
        assertThatThrownBy(() -> FileContentValidator.name("parent/报告.pdf")).isInstanceOf(BizException.class);
        assertThatThrownBy(() -> FileContentValidator.name("parent\\报告.pdf")).isInstanceOf(BizException.class);
    }

    private static byte[] ascii(String header) {
        return header.getBytes(StandardCharsets.ISO_8859_1);
    }
}
