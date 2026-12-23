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
import cn.zclabs.panova.modules.system.infrastructure.file.FileObjectWriter.UploadSource;
import cn.zclabs.panova.plugins.file.storage.api.FileStorage;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileObjectMetadataDTO;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileUploadRulesDTO;
import cn.zclabs.panova.plugins.file.storage.api.dto.StoredFileObjectDTO;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 验证可读文件名、重名重试和流式上传边界
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-16
 */
class FileObjectWriterTest {

    /** 默认上传规则 */
    private static final FileUploadRulesDTO RULES = new FileUploadRulesDTO(Set.of(
        "png", "jpg", "jpeg", "gif", "webp", "pdf", "txt", "csv", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
        "mp4", "mp3", "wav", "zip", "7z", "rar", "gz", "tar"), 100L * 1024 * 1024);

    @Test
    void extensionsAreMatchedCaseInsensitively() {
        assertThat(RULES.allows("PDF")).isTrue();
        assertThat(RULES.allows("exe")).isFalse();
    }

    @Test
    void extensionsOutsideTheAllowListAreRejectedBeforeReadingContent() throws IOException {
        var storage = mock(FileStorage.class);
        var input = mock(InputStream.class);

        for (String name : new String[]{"page.html", "image.svg", "setup.exe", "README"}) {
            assertThatThrownBy(() -> FileObjectWriter.write(storage, "tenant/10",
                new UploadSource(name, null, input), RULES))
                .isInstanceOf(BizException.class)
                .extracting("messageKey").isEqualTo("file.type.not-allowed");
        }
        verifyNoInteractions(storage, input);
    }

    @Test
    void actualSizeIsCountedWithoutUsingAvailableOrClosingTheCallerStream() throws IOException {
        var storage = mock(FileStorage.class);
        byte[] content = "archived document".getBytes(StandardCharsets.UTF_8);
        var input = spy(new ByteArrayInputStream(content));
        when(input.available()).thenReturn(0);
        when(storage.code()).thenReturn("local-primary");
        when(storage.createKey(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        doAnswer(invocation -> {
            InputStream original = invocation.getArgument(1);
            FileObjectMetadataDTO metadata = invocation.getArgument(2);
            assertThat(metadata.size()).isEqualTo(content.length);
            assertThat(original.readAllBytes()).isEqualTo(content);
            return null;
        }).when(storage).write(anyString(), any(InputStream.class), any(FileObjectMetadataDTO.class));

        StoredFileObjectDTO result = FileObjectWriter.write(storage, "tenant/10",
            new UploadSource("archive.txt", null, input), RULES);

        assertThat(result.size()).isEqualTo(content.length);
        assertThat(result.mimeType()).isEqualTo("text/plain");
        assertThat(result.storageCode()).isEqualTo("local-primary");
        assertThat(result.objectKey()).matches("tenant/10/\\d{4}/\\d{2}/\\d{2}/\\d{17}_archive_[0-9a-f]{8}\\.txt");
        verify(storage).write(eq(result.objectKey()), any(InputStream.class),
            argThat(metadata -> metadata.size() == content.length && "text/plain".equals(metadata.contentType())
                && metadata.contentDisposition().startsWith("attachment")
                && metadata.contentDisposition().contains("archive.txt")));
        verify(input, never()).close();
    }

    @Test
    void downloadDispositionKeepsNonAsciiNamesInAnAsciiHeader() {
        String disposition = FileObjectWriter.downloadDisposition("合同.pdf");

        assertThat(disposition).startsWith("attachment").contains("filename*=UTF-8''%E5%90%88%E5%90%8C.pdf");
        assertThat(disposition.chars().allMatch(c -> c < 128)).isTrue();
    }

    @Test
    void oversizedContentIsRejectedBeforeAnyObjectWrite() {
        var storage = mock(FileStorage.class);
        var oneMb = new FileUploadRulesDTO(Set.of("txt"), 1024 * 1024);

        assertThatThrownBy(() -> FileObjectWriter.write(storage, "tenant/10",
            new UploadSource("archive.txt", null, new ByteArrayInputStream(new byte[1024 * 1024 + 1])), oneMb))
            .isInstanceOf(BizException.class)
            .extracting("messageKey").isEqualTo("file.size.invalid");

        verifyNoInteractions(storage);
    }

    @Test
    void failedInputReadDoesNotCreateAStorageObject() throws IOException {
        var storage = mock(FileStorage.class);
        var input = mock(InputStream.class);
        when(input.read(any(byte[].class))).thenThrow(new IOException("input failed"));

        assertThatThrownBy(() -> FileObjectWriter.write(storage, "tenant/10",
            new UploadSource("archive.txt", null, input), RULES)).isInstanceOf(BizException.class);

        verify(storage, never()).createKey(anyString());
        verify(storage, never()).write(anyString(), any(InputStream.class), any(FileObjectMetadataDTO.class));
        verify(storage, never()).delete(anyString());
        verify(input, never()).close();
    }

    @Test
    void platformFilenameIncludesSanitizedBusinessNumberAndKeepsOriginalMetadata() {
        var storage = mock(FileStorage.class);
        when(storage.createKey(anyString())).thenAnswer(invocation -> invocation.getArgument(0));

        StoredFileObjectDTO result = FileObjectWriter.write(storage, "platform",
            new UploadSource("合同:扫描?.TXT", "SO/2026\\10:09", document()), RULES);

        assertThat(result.objectKey()).matches(
            "platform/\\d{4}/\\d{2}/\\d{2}/\\d{17}_SO_2026_10_09_合同_扫描__[0-9a-f]{8}\\.txt");
        assertThat(result.originalName()).isEqualTo("合同:扫描?.TXT");
        assertThat(result.extension()).isEqualTo("txt");
        String[] segments = result.objectKey().split("/");
        assertThat(segments[4]).startsWith(String.join("", segments[1], segments[2], segments[3]));
    }

    @Test
    void directUploadKeysFollowTheServerUploadLayout() {
        var storage = mock(FileStorage.class);
        when(storage.createKey(anyString())).thenAnswer(invocation -> "prefix/" + invocation.getArgument(0));

        String key = FileObjectWriter.newKey(storage, "tenant/10",
            new CheckedUpload("合同.pdf", "pdf", "application/pdf", 10), "SO-1");

        assertThat(key).matches("prefix/tenant/10/\\d{4}/\\d{2}/\\d{2}/\\d{17}_SO-1_合同_[0-9a-f]{8}\\.pdf");
        assertThat(FileObjectWriter.allowedExtension("合同.PDF", RULES)).isEqualTo("pdf");
        assertThatThrownBy(() -> FileObjectWriter.allowedExtension("setup.exe", RULES))
            .isInstanceOf(BizException.class)
            .extracting("messageKey").isEqualTo("file.type.not-allowed");
        assertThat(FileContentValidator.expectedMime("pdf")).isEqualTo("application/pdf");
        assertThat(FileContentValidator.expectedMime("unknownext")).isEqualTo("application/octet-stream");
    }

    @Test
    void longUnicodeNamesFitOneFilesystemSegmentWithoutBreakingCharacters() {
        var storage = mock(FileStorage.class);
        String originalName = "%s.txt".formatted("合同📄".repeat(40));
        when(storage.createKey(anyString())).thenAnswer(invocation -> invocation.getArgument(0));

        StoredFileObjectDTO result = FileObjectWriter.write(storage, "tenant/10",
            new UploadSource(originalName, "业务📦".repeat(30), document()), RULES);

        String filename = result.objectKey().substring(result.objectKey().lastIndexOf('/') + 1);
        assertThat(filename.getBytes(StandardCharsets.UTF_8).length).isLessThanOrEqualTo(255);
        assertThat(new String(filename.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8)).isEqualTo(filename);
        assertThat(filename).contains("合同📄", "业务📦").endsWith(".txt");
        assertThat(result.originalName()).isEqualTo(originalName);
    }

    @Test
    void collisionRetriesWithAnotherShortCodeWithoutDeletingTheExistingObject() throws IOException {
        var storage = mock(FileStorage.class);
        byte[] content = "document".getBytes(StandardCharsets.UTF_8);
        UUID first = UUID.fromString("11111111-0000-4000-8000-000000000001");
        UUID second = UUID.fromString("22222222-0000-4000-8000-000000000002");
        when(storage.createKey(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        doThrow(new FileAlreadyExistsException("occupied"))
            .doAnswer(invocation -> {
                InputStream original = invocation.getArgument(1);
                assertThat(original.readAllBytes()).isEqualTo(content);
                return null;
            }).when(storage).write(anyString(), any(InputStream.class), any(FileObjectMetadataDTO.class));

        try (var random = mockStatic(UUID.class)) {
            random.when(UUID::randomUUID).thenReturn(first, second);
            StoredFileObjectDTO result = FileObjectWriter.write(storage, "tenant/10",
                new UploadSource("archive.txt", null, new ByteArrayInputStream(content)), RULES);

            ArgumentCaptor<String> keys = ArgumentCaptor.forClass(String.class);
            verify(storage, times(2)).write(keys.capture(), any(InputStream.class),
                argThat(metadata -> metadata.size() == content.length && "text/plain".equals(metadata.contentType())));
            assertThat(keys.getAllValues().get(0)).endsWith("_11111111.txt");
            assertThat(keys.getAllValues().get(1)).endsWith("_22222222.txt").isEqualTo(result.objectKey());
            verify(storage, never()).delete(anyString());
        }
    }

    @Test
    void repeatedCollisionsStopAfterThreeAttemptsWithoutDeletingAnyExistingObject() throws IOException {
        var storage = mock(FileStorage.class);
        when(storage.createKey(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        doThrow(new FileAlreadyExistsException("occupied"))
            .when(storage).write(anyString(), any(InputStream.class), any(FileObjectMetadataDTO.class));

        assertThatThrownBy(() -> FileObjectWriter.write(storage, "tenant/10",
            new UploadSource("archive.txt", null, document()), RULES))
            .isInstanceOf(BizException.class);

        verify(storage, times(3)).write(anyString(), any(InputStream.class), any(FileObjectMetadataDTO.class));
        verify(storage, never()).delete(anyString());
    }

    /**
     * 内容为 document 的原件流
     *
     * @return {@link InputStream} 新的内存流
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private static InputStream document() {
        return new ByteArrayInputStream("document".getBytes(StandardCharsets.UTF_8));
    }
}
