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

import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.datascope.write.DataScopeWriteGuard;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.api.enums.FileUploadMode;
import cn.zclabs.panova.modules.system.api.enums.TenantQuotaType;
import cn.zclabs.panova.modules.system.application.assembler.SysFileAssembler;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileUploadItemDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileUploadPayloadDTO;
import cn.zclabs.panova.modules.system.application.guard.FileAccessGuard;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUsageRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.setting.FileUploadSetting;
import cn.zclabs.panova.modules.system.infrastructure.file.FileObjectStorage;
import cn.zclabs.panova.modules.system.infrastructure.file.FileProperties;
import cn.zclabs.panova.modules.system.infrastructure.file.FileStorageRegistry;
import cn.zclabs.panova.plugins.file.storage.api.FileStorage;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileObjectMetadataDTO;
import cn.zclabs.panova.plugins.file.storage.api.dto.FilePresignedPutDTO;
import cn.zclabs.panova.plugins.file.storage.api.dto.StoredFileObjectDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 附件上传的准备、直传对象核对和到期清理测试，存储为替身，上传规则取默认设置（100 MiB）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-09
 */
class SysFileUploadPreparationTest {

    /** 文件仓储替身 */
    private final SysFileRepository repository = mock(SysFileRepository.class);

    /** 存储注册表替身 */
    private final FileStorageRegistry registry = mock(FileStorageRegistry.class);

    /** 上传存储替身 */
    private final FileStorage storage = mock(FileStorage.class);

    /** 系统设置替身 */
    private final SysSettingValueService settings = mock(SysSettingValueService.class);

    /** 存储配置和配额共用同一份租户信息 */
    private final SysTenantRepository tenants = mock(SysTenantRepository.class);

    /** 被测用例，对象读写使用真实的 FileObjectStorage */
    private final SysFileService service = new SysFileService(repository, tenants, settings,
        new SysTenantQuotaService(repository, tenants, mock(SysTenantUsageRepository.class), mock(SysTenantUserRepository.class)),
        mock(OperationLogRecorder.class, RETURNS_MOCKS),
        Mappers.getMapper(SysFileAssembler.class),
        mock(DataScopeWriteGuard.class),
        mock(FileAccessGuard.class), registry, new FileObjectStorage(registry, new FileProperties()),
        new FileProperties());

    @BeforeEach
    void setUp() throws Exception {
        var messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        new I18nUtils(messages);
        LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
        WorkspaceTestSupport.bindUser(UserContext.ofSystem());
        WorkspaceTestSupport.enter(10L);
        DataScopeContextHolder.set(DataScopeContext.scoped());
        SysTenant tenant = mock(SysTenant.class);
        when(tenant.getId()).thenReturn(10L);
        when(tenant.quotaLimit(TenantQuotaType.FILE_STORAGE_BYTES)).thenReturn(1024L);
        when(tenants.findById(10L)).thenReturn(tenant);
        when(settings.getFileUploadSetting(any())).thenReturn(FileUploadSetting.defaultSetting());
        when(registry.getDefault()).thenReturn(storage);
        when(registry.get("rustfs")).thenReturn(storage);
        when(storage.code()).thenReturn("rustfs");
        when(storage.createKey(anyString())).thenAnswer(call -> "panova/" + call.getArgument(0));
        when(storage.presignPut(anyString(), any(FileObjectMetadataDTO.class), any())).thenAnswer(call ->
            new FilePresignedPutDTO("https://files.test/" + call.getArgument(0) + "?X-Amz-Signature=abc",
                Map.of("if-none-match", "*"), Instant.now().plus(Duration.ofHours(1))));
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
        DataScopeContextHolder.clear();
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void batchChecksEachFileAgainstOneQuotaSnapshot() {
        when(repository.countQuotaBytes(10L)).thenReturn(1014L);
        var preparation = service.prepareUploads(List.of(new SysFileUploadItemDTO("a.pdf", 10L),
            new SysFileUploadItemDTO("b.pdf", 11L), new SysFileUploadItemDTO("c.pdf", 10L)), "SO-1", null);

        assertThat(preparation.payload().items()).extracting(SysFileUploadPayloadDTO.Item::accepted)
            .containsExactly(true, false, true);
        verify(tenants).findById(10L);
        verify(repository).countQuotaBytes(10L);
    }

    @Test
    void directUploadSignsAcceptedFilesAndKeepsRejectedOnesWithReasons() throws Exception {
        when(storage.directUpload()).thenReturn(true);

        var preparation = service.prepareUploads(List.of(new SysFileUploadItemDTO("合同.pdf", 10L),
            new SysFileUploadItemDTO("setup.exe", 1L),
            new SysFileUploadItemDTO("big.pdf", 101L * 1024 * 1024)), "SO-1", "CONTRACT");

        SysFileUploadPayloadDTO payload = preparation.payload();
        assertThat(payload.mode()).isEqualTo(FileUploadMode.PRESIGNED_PUT);
        assertThat(payload.storageCode()).isEqualTo("rustfs");
        assertThat(payload.category()).isEqualTo("CONTRACT");
        assertThat(payload.items().get(0).objectKey()).startsWith("panova/tenant/10/").endsWith(".pdf")
            .contains("_SO-1_");
        assertThat(payload.items().get(0).mimeType()).isEqualTo("application/pdf");
        assertThat(payload.items().get(1).reason()).isEqualTo("不允许上传 exe 类型的文件");
        assertThat(payload.items().get(2).reason()).isEqualTo("文件大小超出限制");
        assertThat(preparation.files().get(0).url()).contains(payload.items().get(0).objectKey());
        assertThat(preparation.files().get(0).headers()).containsEntry("if-none-match", "*");
        assertThat(preparation.files().get(1).url()).isNull();
        assertThat(preparation.files().get(2).reason()).isEqualTo("文件大小超出限制");
        assertThat(preparation.expiresAt()).isAfter(Instant.now().plus(Duration.ofMinutes(59)));
        assertThat(JsonUtils.toJson(payload)).doesNotContain("X-Amz-Signature", "https://");
        verify(storage).presignPut(eq(payload.items().get(0).objectKey()),
            argThat(metadata -> metadata.size() == 10L && "application/pdf".equals(metadata.contentType())
                && metadata.contentDisposition().contains("attachment")), eq(Duration.ofHours(1)));
    }

    @Test
    void storageWithoutDirectUploadFallsBackToServerUploads() throws Exception {
        var preparation = service.prepareUploads(List.of(new SysFileUploadItemDTO("a.txt", 3L)), null, null);

        assertThat(preparation.payload().mode()).isEqualTo(FileUploadMode.SERVER);
        assertThat(preparation.payload().items().getFirst().objectKey()).isNull();
        assertThat(preparation.files().getFirst().url()).isNull();
        assertThat(preparation.expiresAt()).isNull();
        verify(storage, never()).presignPut(anyString(), any(FileObjectMetadataDTO.class), any());
    }

    @Test
    void uploadedObjectsAreCheckedAndDeletedWhenTheyDoNotMatch() throws Exception {
        var item = new SysFileUploadPayloadDTO.Item(0, "合同.pdf", "pdf", "application/pdf", 10, "k/1.pdf", null);
        when(storage.head("k/1.pdf")).thenReturn(Optional.of(new FileObjectMetadataDTO(10, "application/pdf", null)));
        when(storage.read("k/1.pdf", 0, 10)).thenReturn(new ByteArrayInputStream("%PDF-1.7\n%".getBytes()));

        StoredFileObjectDTO stored = service.verifyUploaded("rustfs", item);

        assertThat(stored.objectKey()).isEqualTo("k/1.pdf");
        assertThat(stored.size()).isEqualTo(10);
        verify(storage, never()).delete(anyString());

        when(storage.read("k/1.pdf", 0, 10)).thenReturn(new ByteArrayInputStream("not a pdf!".getBytes()));
        assertRejected(item, "file.type.invalid");
        when(storage.head("k/1.pdf")).thenReturn(Optional.of(new FileObjectMetadataDTO(11, "application/pdf", null)));
        assertRejected(item, "file.size.invalid");
        when(storage.head("k/1.pdf")).thenReturn(Optional.empty());
        assertRejected(item, "file.upload.not-received");
    }

    @Test
    void expiredUploadsRemoveOnlyObjectsThatWereNeverRegistered() throws Exception {
        Instant since = Instant.parse("2026-10-28T00:00:00Z");
        when(repository.findRegisteredKeys("rustfs", List.of("a", "b", "c"), since)).thenReturn(Set.of("a"));

        assertThat(service.removeUnregisteredObjects("rustfs", List.of("a", "b", "c"), since)).isEqualTo(2);

        verify(storage).delete("b");
        verify(storage).delete("c");
        verify(storage, never()).delete("a");
    }

    @Test
    void failedRemovalOfUnregisteredObjectIsReportedAfterTryingTheRest() throws Exception {
        Instant since = Instant.parse("2026-10-28T00:00:00Z");
        when(repository.findRegisteredKeys("rustfs", List.of("a", "b", "c"), since)).thenReturn(Set.of("a"));
        doThrow(new IOException("存储暂时不可用")).when(storage).delete("b");

        assertThatThrownBy(() -> service.removeUnregisteredObjects("rustfs", List.of("a", "b", "c"), since))
            .isInstanceOf(IllegalStateException.class);

        verify(storage).delete("b");
        verify(storage).delete("c");
        verify(storage, never()).delete("a");
    }

    /**
     * 断言核对失败并删除了对象
     *
     * @param item       待核对的文件
     * @param messageKey 预期的 i18n 键
     * @throws Exception 存储替身声明的异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private void assertRejected(SysFileUploadPayloadDTO.Item item, String messageKey) throws Exception {
        clearInvocations(storage);
        assertThatThrownBy(() -> service.verifyUploaded("rustfs", item))
            .isInstanceOfSatisfying(BizException.class, error -> assertThat(error.getMessageKey()).isEqualTo(messageKey));
        verify(storage).delete("k/1.pdf");
    }
}
