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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.modules.system.api.enums.FileRemovePolicy;
import cn.zclabs.panova.modules.system.api.file.SysFileApi;
import cn.zclabs.panova.modules.system.api.file.spi.FileBusinessType;
import cn.zclabs.panova.modules.system.application.assembler.SysFileAssembler;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileUploadDTO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 验证上传入口的业务归属、复用隔离和流所有权
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-09
 */
class SysFileApiServiceTest {

    /** 销售订单附件类型 */
    private static final FileBusinessType ORDER = FileBusinessType.of("sales", "order");

    /** 本地存档文件的隔离目录 */
    @TempDir
    private Path directory;

    @Test
    void pathUploadDerivesNameAndClosesTheOpenedStream() throws IOException {
        Path file = Path.of(directory.toString(), "archive.txt");
        byte[] content = new byte[]{1, 2, 3};
        Files.write(file, content);
        var operations = mock(SysFileService.class);
        var api = new SysFileApiService(operations, mock(SysFileAssembler.class));
        var opened = new AtomicReference<InputStream>();
        when(operations.create(any(SysFileUploadDTO.class), any(InputStream.class))).thenAnswer(invocation -> {
            SysFileUploadDTO command = invocation.getArgument(0);
            InputStream input = invocation.getArgument(1);
            assertThat(command.name()).isEqualTo("archive.txt");
            assertThat(command).isEqualTo(SysFileUploadDTO.builder().name("archive.txt").build());
            assertThat(input.readAllBytes()).isEqualTo(content);
            opened.set(input);
            return null;
        });

        api.create(file);

        assertThatThrownBy(() -> opened.get().read()).isInstanceOf(IOException.class);
    }

    @Test
    void pathUploadAlsoClosesItsStreamWhenStorageFails() throws IOException {
        Path file = Path.of(directory.toString(), "archive.txt");
        Files.writeString(file, "archive");
        var operations = mock(SysFileService.class);
        var api = new SysFileApiService(operations, mock(SysFileAssembler.class));
        var opened = new AtomicReference<InputStream>();
        when(operations.create(any(SysFileUploadDTO.class), any(InputStream.class))).thenAnswer(invocation -> {
            opened.set(invocation.getArgument(1));
            throw new IllegalStateException("storage failed");
        });

        assertThatThrownBy(() -> api.create(file)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> opened.get().read()).isInstanceOf(IOException.class);
    }

    @Test
    void namedStreamUploadLeavesTheCallerStreamOpen() throws IOException {
        var operations = mock(SysFileService.class);
        var api = new SysFileApiService(operations, mock(SysFileAssembler.class));
        var input = spy(new ByteArrayInputStream(new byte[]{1, 2, 3}));

        api.create("archive.txt", input);

        verify(operations).create(SysFileUploadDTO.builder().name("archive.txt").build(), input);
        verify(input, never()).close();
    }

    @Test
    void byteArrayUploadDoesNotRequireSizeStorageOrBusinessMetadata() {
        var operations = mock(SysFileService.class);
        var api = new SysFileApiService(operations, mock(SysFileAssembler.class));
        byte[] content = new byte[]{1, 2, 3};
        when(operations.create(any(SysFileUploadDTO.class), any(InputStream.class))).thenAnswer(invocation -> {
            SysFileUploadDTO command = invocation.getArgument(0);
            InputStream input = invocation.getArgument(1);
            assertThat(command).isEqualTo(SysFileUploadDTO.builder().name("archive.txt").build());
            assertThat(input.readAllBytes()).isEqualTo(content);
            return null;
        });

        api.create("archive.txt", content);

        verify(operations).create(any(SysFileUploadDTO.class), any(InputStream.class));
    }

    @Test
    void moduleAndBusinessMetadataReachEveryUploadOverload() throws IOException {
        Path file = Path.of(directory.toString(), "archive.txt");
        byte[] content = new byte[]{1, 2, 3};
        Files.write(file, content);
        var operations = mock(SysFileService.class);
        var api = new SysFileApiService(operations, mock(SysFileAssembler.class));
        when(operations.create(any(SysFileUploadDTO.class), any(InputStream.class))).thenAnswer(invocation -> {
            SysFileUploadDTO command = invocation.getArgument(0);
            InputStream input = invocation.getArgument(1);
            assertThat(command)
                .extracting(SysFileUploadDTO::businessModule, SysFileUploadDTO::businessType,
                    SysFileUploadDTO::businessId, SysFileUploadDTO::businessNo)
                .containsExactly("sales", "order", 22L, "SO-22");
            assertThat(input.readAllBytes()).isEqualTo(content);
            return null;
        });
        var files = api.module(ORDER).business(22L, "SO-22");

        files.create("archive.txt", content);
        files.create("archive.txt", new ByteArrayInputStream(content));
        files.create(file);

        verify(operations, times(3)).create(any(SysFileUploadDTO.class), any(InputStream.class));
    }

    @Test
    void reusingBoundTypeDoesNotMixBusinessRecords() {
        var operations = mock(SysFileService.class);
        var api = new SysFileApiService(operations, mock(SysFileAssembler.class));
        var orderFiles = api.module(ORDER);
        var firstOrder = orderFiles.business(11L, "SO-11");
        var secondOrder = orderFiles.business(22L, null);
        byte[] content = new byte[]{1};

        firstOrder.create("first.txt", content);
        secondOrder.create("second.txt", content);
        orderFiles.create("module.txt", content);
        api.create("independent.txt", content);

        var commands = ArgumentCaptor.forClass(SysFileUploadDTO.class);
        verify(operations, times(4)).create(commands.capture(), any(InputStream.class));
        assertThat(commands.getAllValues())
            .extracting(SysFileUploadDTO::businessModule, SysFileUploadDTO::businessType,
                SysFileUploadDTO::businessId, SysFileUploadDTO::businessNo)
            .containsExactly(
                tuple("sales", "order", 11L, "SO-11"),
                tuple("sales", "order", 22L, null),
                tuple("sales", "order", null, null),
                tuple(null, null, null, null));
    }

    @Test
    void laterBusinessRecordReplacesTheEarlierOne() {
        var operations = mock(SysFileService.class);
        var api = new SysFileApiService(operations, mock(SysFileAssembler.class));

        api.module(ORDER).business(11L, "SO-11").business(22L, null).create("archive.txt", new byte[]{1});

        verify(operations).create(eq(SysFileUploadDTO.builder()
            .name("archive.txt").businessModule("sales").businessType("order").businessId(22L).build()),
            any(InputStream.class));
    }

    @Test
    void selectingAnotherTypeStartsWithoutTheEarlierBusinessRecord() {
        var operations = mock(SysFileService.class);
        var api = new SysFileApiService(operations, mock(SysFileAssembler.class));
        SysFileApi order = api.module(ORDER).business(22L, "SO-22");

        order.module(FileBusinessType.of("purchase", "invoice")).create("purchase.txt", new byte[]{1});
        order.create("order.txt", new byte[]{2});

        var uploads = ArgumentCaptor.forClass(SysFileUploadDTO.class);
        verify(operations, times(2)).create(uploads.capture(), any(InputStream.class));
        assertThat(uploads.getAllValues())
            .extracting(SysFileUploadDTO::businessModule, SysFileUploadDTO::businessType,
                SysFileUploadDTO::businessId, SysFileUploadDTO::businessNo)
            .containsExactly(
                tuple("purchase", "invoice", null, null),
                tuple("sales", "order", 22L, "SO-22"));
    }

    @Test
    void boundTypeIsUsedForQueriesBindingAndBusinessRemoval() {
        var operations = mock(SysFileService.class);
        var api = new SysFileApiService(operations, mock(SysFileAssembler.class));
        SysFileApi order = api.module(ORDER).business(99L, "SO-99");

        order.list(22L);
        order.bind(100L, 22L, "SO-22", 0);
        order.onBusinessRemoved(List.of(22L));

        verify(operations).listByBusiness("sales", "order", 22L);
        verify(operations).bind(100L, ORDER, 22L, "SO-22", 0);
        verify(operations).onBusinessRemoved(ORDER, List.of(22L));
        verifyNoMoreInteractions(operations);
    }

    @Test
    void unbindDelegatesToTheFileService() {
        var operations = mock(SysFileService.class);
        var api = new SysFileApiService(operations, mock(SysFileAssembler.class));

        api.unbind(100L, 3);

        verify(operations).unbind(100L, 3);
    }

    @Test
    void businessOperationsRequireABoundType() {
        var operations = mock(SysFileService.class);
        var api = new SysFileApiService(operations, mock(SysFileAssembler.class));

        assertThatThrownBy(() -> api.list(22L)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> api.bind(100L, 22L, null, 0)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> api.onBusinessRemoved(List.of(22L))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> api.module(null)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(operations);
    }

    @Test
    void businessTypeRequiresModuleAndKeepsAttachmentsByDefault() {
        assertThatThrownBy(() -> FileBusinessType.of(" ", "order"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FileBusinessType.of(null, "order"))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(ORDER.removePolicy()).isEqualTo(FileRemovePolicy.KEEP);
        assertThat(FileBusinessType.of("sales", "order").withRemovePolicy(null).removePolicy()).isEqualTo(FileRemovePolicy.KEEP);
        assertThat(FileBusinessType.parse("sales:order")).isEqualTo(ORDER);
    }

    @Test
    void boundEntriesBelongToTheirApiInstance() {
        var firstOperations = mock(SysFileService.class);
        var secondOperations = mock(SysFileService.class);
        var first = new SysFileApiService(firstOperations, mock(SysFileAssembler.class));
        var second = new SysFileApiService(secondOperations, mock(SysFileAssembler.class));

        first.module(ORDER).business(11L, "SO-11").create("first.txt", new byte[]{1});
        second.module(ORDER).business(22L, "SO-22").create("second.txt", new byte[]{2});

        verify(firstOperations).create(
            argThat((SysFileUploadDTO command) -> command.businessId().equals(11L)), any(InputStream.class));
        verify(secondOperations).create(
            argThat((SysFileUploadDTO command) -> command.businessId().equals(22L)), any(InputStream.class));
        verifyNoMoreInteractions(firstOperations, secondOperations);
    }
}
