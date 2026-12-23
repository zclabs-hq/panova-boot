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
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.plugins.file.storage.api.FileStorage;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileObjectMetadataDTO;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileShareLinkDTO;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 分享链接：使用对象保存的下载头，链接中不覆盖；原件不存在时不生成链接
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-02
 */
class FileObjectStorageShareTest {

    /** 存储替身 */
    private final FileStorage storage = mock(FileStorage.class);

    /** 被测对象 */
    private final FileObjectStorage objects;

    FileObjectStorageShareTest() throws IOException {
        FileStorageRegistry registry = mock(FileStorageRegistry.class);
        when(registry.get("rustfs")).thenReturn(storage);
        when(storage.maxShareSeconds()).thenReturn(604_800L);
        when(storage.share(anyString(), any())).thenReturn(new FileShareLinkDTO("https://files", Instant.now()));
        objects = new FileObjectStorage(registry, new FileProperties());
    }

    @Test
    void newObjectsAreSharedWithoutResponseOverrides() throws IOException {
        when(storage.head("key")).thenReturn(Optional.of(new FileObjectMetadataDTO(1, "application/pdf", "attachment")));

        objects.share(file(), 3600, 7200);

        verify(storage).share("key", Duration.ofHours(1));
    }

    @Test
    void durationBeyondTheUploadRuleIsRejectedEvenIfTheDriverAllowsIt() throws IOException {
        assertThatThrownBy(() -> objects.share(file(), 7201, 7200))
            .isInstanceOf(BizException.class)
            .extracting("messageKey").isEqualTo("file.share.duration");
        verify(storage, never()).share(anyString(), any());
    }

    @Test
    void invalidSigningInputIsReportedAsStorageFailure() throws IOException {
        when(storage.head("key")).thenReturn(Optional.of(new FileObjectMetadataDTO(1, "application/pdf", "attachment")));
        when(storage.share("key", Duration.ofHours(1))).thenThrow(new IllegalArgumentException("invalid object key"));

        assertThatThrownBy(() -> objects.share(file(), 3600, 7200))
            .isInstanceOf(BizException.class)
            .extracting("messageKey").isEqualTo("file.storage.failed");
    }

    @Test
    void missingObjectIsNotShared() throws IOException {
        when(storage.head("key")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> objects.share(file(), 3600, 7200))
            .isInstanceOf(BizException.class)
            .extracting("messageKey").isEqualTo("file.content.missing");
        verify(storage, never()).share(anyString(), any());
    }

    /**
     * RustFS 中名为「合同.pdf」的文件
     *
     * @return {@link SysFile} 文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-02
     */
    private static SysFile file() {
        SysFile file = SysFile.builder()
            .originalName("合同.pdf")
            .storageCode("rustfs")
            .objectKey("key")
            .sizeBytes(1L)
            .build();
        file.setId(1L);
        return file;
    }
}
