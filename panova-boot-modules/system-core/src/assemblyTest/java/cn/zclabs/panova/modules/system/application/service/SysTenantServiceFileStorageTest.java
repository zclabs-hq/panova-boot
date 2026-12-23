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

import cn.zclabs.panova.modules.system.api.enums.TenantQuotaType;
import cn.zclabs.panova.modules.system.domain.valueobject.TenantQuotas;
import java.util.Map;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.application.assembler.SysTenantAssembler;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantQuotaUpdateDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantUpdateDTO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.api.enums.TenantStatus;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.infrastructure.file.FileStorageRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户指定文件存储的校验：留空使用默认存储，指定的存储必须可接收上传；版本过期未写入时报错
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-02
 */
@ExtendWith(MockitoExtension.class)
class SysTenantServiceFileStorageTest {
    @Mock(answer = Answers.RETURNS_MOCKS)
    private OperationLogRecorder operationLogRecorder;

    @Mock
    private SysTenantAssembler sysTenantAssembler;

    @Mock
    private SysTenantRepository sysTenantRepository;

    @Mock
    private SysTenantUserService sysTenantUserService;

    @Mock
    private SysUserService sysUserService;

    @Mock
    private SysLoginSessionService sysLoginSessionService;

    @Mock
    private FileStorageRegistry fileStorageRegistry;

    @InjectMocks
    private SysTenantService sysTenantService;

    @BeforeEach
    void setUp() {
        SysTenant existing = new SysTenant();
        existing.setId(1L);
        existing.setStatus(TenantStatus.ACTIVE.getCode());
        existing.setVersion(3);
        existing.setQuotaOverrides(new TenantQuotas(Map.of(TenantQuotaType.MEMBER_COUNT, 50L)));
        when(sysTenantRepository.findById(1L)).thenReturn(existing);
        lenient().when(sysTenantAssembler.toUpdateEntity(any())).thenAnswer(invocation -> {
            SysTenantUpdateDTO dto = invocation.getArgument(0);
            SysTenant tenant = new SysTenant();
            tenant.setId(dto.getId());
            tenant.setFileStorageCode(dto.getFileStorageCode());
            return tenant;
        });
    }

    @Test
    void blankStorageMeansTheDefaultStorageAndIsWrittenAsNull() {
        when(sysTenantRepository.update(any())).thenReturn(true);

        sysTenantService.update(updateDTO("  "));

        var saved = ArgumentCaptor.forClass(SysTenant.class);
        verify(sysTenantRepository).update(saved.capture());
        assertThat(saved.getValue().getFileStorageCode()).isNull();
        verify(fileStorageRegistry, never()).getUploadable(anyString());
    }

    @Test
    void assignedStorageMustAcceptUploads() {
        when(sysTenantRepository.update(any())).thenReturn(true);

        sysTenantService.update(updateDTO(" tenant-s3 "));

        var saved = ArgumentCaptor.forClass(SysTenant.class);
        verify(fileStorageRegistry).getUploadable("tenant-s3");
        verify(sysTenantRepository).update(saved.capture());
        assertThat(saved.getValue().getFileStorageCode()).isEqualTo("tenant-s3");
    }

    @Test
    void disabledStorageCannotBeAssigned() {
        when(fileStorageRegistry.getUploadable("archive")).thenThrow(BizException.i18n("file.storage.disabled"));

        assertThatThrownBy(() -> sysTenantService.update(updateDTO("archive")))
            .isInstanceOf(BizException.class)
            .extracting("messageKey").isEqualTo("file.storage.disabled");
        verify(sysTenantRepository, never()).update(any());
    }

    @Test
    void staleVersionFailsInsteadOfReportingSuccess() {
        when(sysTenantRepository.update(any())).thenReturn(false);

        assertThatThrownBy(() -> sysTenantService.update(updateDTO("")))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE));
    }

    @Test
    void basicUpdateKeepsExistingQuotaOverrides() {
        when(sysTenantRepository.update(any())).thenReturn(true);

        sysTenantService.update(updateDTO(""));

        var saved = ArgumentCaptor.forClass(SysTenant.class);
        verify(sysTenantRepository).update(saved.capture());
        assertThat(saved.getValue().getQuotaOverrides().limitOf(TenantQuotaType.MEMBER_COUNT, null)).isEqualTo(50);
    }

    @Test
    void staleQuotaVersionFailsByOptimisticLock() {
        assertThatThrownBy(() -> sysTenantService.updateQuotas(1L,
            new SysTenantQuotaUpdateDTO(JsonUtils.newObjectNode(), 2)))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE));
        verify(sysTenantRepository, never()).update(any());

        when(sysTenantRepository.update(any())).thenReturn(false);

        assertThatThrownBy(() -> sysTenantService.updateQuotas(1L,
            new SysTenantQuotaUpdateDTO(JsonUtils.newObjectNode(), 3)))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE));

        var saved = ArgumentCaptor.forClass(SysTenant.class);
        verify(sysTenantRepository).update(saved.capture());
        assertThat(saved.getValue().getVersion()).isEqualTo(3);
    }

    private static SysTenantUpdateDTO updateDTO(String fileStorageCode) {
        var dto = new SysTenantUpdateDTO();
        dto.setId(1L);
        dto.setVersion(0);
        dto.setName("示例租户");
        dto.setFullName("示例租户有限责任公司");
        dto.setFileStorageCode(fileStorageCode);
        return dto;
    }
}
