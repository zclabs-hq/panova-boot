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

import cn.zclabs.panova.common.context.*;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.datascope.write.DataScopeWriteGuard;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.application.assembler.SysFileAssembler;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileUploadDTO;
import cn.zclabs.panova.modules.system.application.guard.FileAccessGuard;
import cn.zclabs.panova.modules.system.domain.constants.SystemFileTypes;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.infrastructure.file.*;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileUploadRulesDTO;
import cn.zclabs.panova.plugins.file.storage.api.dto.StoredFileObjectDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/**
 * 手写签名文件的保存位置、规则和类型核对测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-16
 */
class SysFileServiceSignatureTest {

    /**
     * 文件仓储替身
     */
    private final SysFileRepository repository = mock(SysFileRepository.class);

    /**
     * 文件资源的写范围检查
     */
    private final DataScopeWriteGuard writeGuard = mock(DataScopeWriteGuard.class);

    /**
     * 原件读写替身
     */
    private final FileObjectStorage objects = mock(FileObjectStorage.class);

    /**
     * 对象装配器替身
     */
    private final SysFileAssembler assembler = mock(SysFileAssembler.class);

    /**
     * 被测用例
     */
    private final SysFileService service = new SysFileService(repository, mock(SysTenantRepository.class),
        mock(SysSettingValueService.class),
        org.mockito.Mockito.mock(SysTenantQuotaService.class), mock(OperationLogRecorder.class, RETURNS_MOCKS),
        assembler, writeGuard,
        new FileAccessGuard(new FileAccessRegistry(List.of())),
        mock(FileStorageRegistry.class), objects,
        new FileProperties());

    @BeforeEach
    void setUp() {
        WorkspaceTestSupport.bindUser(UserContext.ofSystem());
        WorkspaceTestSupport.enter(10L);
        DataScopeContextHolder.set(DataScopeContext.scoped());
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
        DataScopeContextHolder.clear();
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void signatureIsStoredInPlatformWorkspaceAsPngWithinTheSizeLimit() {
        var object = new StoredFileObjectDTO("local", "platform/s", "signature.png", "png", "image/png", 9);
        when(objects.storeGenerated(any(), any(), any(), any())).thenReturn(object);
        when(assembler.toNewEntity(any(), any(), any(), any())).thenReturn(new SysFile());
        doAnswer(_ -> {
            assertThat(UserContextHolder.tenantId()).isNull();
            assertThat(DataScopeContextHolder.get().isUnscoped()).isTrue();
            return null;
        }).when(writeGuard).assertCreatable(any(), any(), any(), any());

        service.createSignature(7L, new byte[]{1});

        ArgumentCaptor<FileUploadRulesDTO> rules = ArgumentCaptor.forClass(FileUploadRulesDTO.class);
        verify(objects).storeGenerated(any(), rules.capture(), isNull(), any());
        assertThat(rules.getValue().allowedExtensions()).containsExactly("png");
        assertThat(rules.getValue().maxSizeBytes()).isEqualTo(512L * 1024);
        verify(assembler).toNewEntity(eq(object), eq(SysFileUploadDTO.builder().name("signature.png")
            .businessModule("system").businessType("signature").businessId(7L).build()), isNull(), any());
        verify(writeGuard).assertCreatable(any(), any(), any(), any());
        assertThat(UserContextHolder.tenantId()).isEqualTo(10L);
        assertThat(DataScopeContextHolder.get().isUnscoped()).isFalse();
    }

    @Test
    void contentThatIsNotPngIsRejectedByTheFileHeader() {
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0, 0, 0};

        assertThatThrownBy(() -> FileContentValidator.mime(jpeg, SystemFileTypes.SIGNATURE_EXTENSION))
            .isInstanceOfSatisfying(BizException.class,
                error -> assertThat(error.getMessageKey()).isEqualTo("file.type.invalid"));
    }
}
