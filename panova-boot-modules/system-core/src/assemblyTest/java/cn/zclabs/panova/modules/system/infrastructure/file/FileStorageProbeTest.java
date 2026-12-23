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
import cn.zclabs.panova.plugins.file.storage.api.FileStorage;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileObjectMetadataDTO;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 验证测试连接的写入、读取和清理顺序
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-02
 */
class FileStorageProbeTest {

    @Test
    void writesReadsAndDeletesTheProbeObject() throws IOException {
        var storage = mock(FileStorage.class);
        when(storage.createKey(anyString())).thenAnswer(invocation -> "prefix/%s".formatted(
            invocation.<String>getArgument(0)));
        when(storage.head(anyString())).thenReturn(Optional.of(new FileObjectMetadataDTO(1, "text/plain", null)));

        FileStorageProbe.check(storage);

        var order = inOrder(storage);
        order.verify(storage).write(startsWith("prefix/panova-probe/"), any(),
            argThat(metadata -> "text/plain".equals(metadata.contentType())));
        order.verify(storage).head(startsWith("prefix/panova-probe/"));
        order.verify(storage).delete(startsWith("prefix/panova-probe/"));
    }

    @Test
    void missingMetadataFailsAndStillDeletesTheProbeObject() throws IOException {
        var storage = mock(FileStorage.class);
        when(storage.createKey(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        when(storage.head(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> FileStorageProbe.check(storage))
            .isInstanceOf(BizException.class).extracting("messageKey").isEqualTo("file.storage.test.unreadable");
        verify(storage).delete(startsWith("panova-probe/"));
    }
}
