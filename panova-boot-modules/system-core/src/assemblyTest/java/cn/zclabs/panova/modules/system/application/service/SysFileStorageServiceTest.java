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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.modules.system.application.assembler.SysFileStorageAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileStorageCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileStorageTestDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileStorageUpdateDTO;
import cn.zclabs.panova.modules.system.domain.entity.SysFileStorage;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysFileStorageRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.infrastructure.file.FileStorageRegistry;
import cn.zclabs.panova.plugins.file.storage.api.FileStorage;
import cn.zclabs.panova.plugins.file.storage.api.FileStorageDriver;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileObjectMetadataDTO;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileStorageFieldDTO;
import cn.zclabs.panova.plugins.file.storage.api.enums.FileStorageFieldType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/**
 * 存储配置用例：密钥保存规则、默认存储约束、删除检查和连接测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-02
 */
class SysFileStorageServiceTest {

    /** 存储配置仓储替身 */
    private final SysFileStorageRepository repository = mock(SysFileStorageRepository.class);

    /** 注册表替身 */
    private final FileStorageRegistry registry = mock(FileStorageRegistry.class);

    /** 密钥加解密替身；merge 走真实逻辑，加解密用固定前缀模拟 */
    private final SecretCipher secrets = mock(SecretCipher.class);

    /** 文件仓储替身 */
    private final SysFileRepository files = mock(SysFileRepository.class);

    /** 租户存储查询替身 */
    private final SysTenantRepository tenants = mock(SysTenantRepository.class);

    /** 被测用例 */
    private final SysFileStorageService service =
        new SysFileStorageService(files, repository, tenants,
            mock(OperationLogRecorder.class, RETURNS_MOCKS), new SysFileStorageAssemblerImpl(), registry, secrets);

    /** 带必填和可选密钥的驱动替身，用于检查通用密钥保存规则 */
    private final FileStorageDriver driver = mock(FileStorageDriver.class);

    @BeforeEach
    void setUp() {
        WorkspaceTestSupport.enter(null);
        when(driver.provider()).thenReturn("s3");
        when(driver.fields()).thenReturn(List.of(
            FileStorageFieldDTO.of("bucket", FileStorageFieldType.TEXT, true, null),
            FileStorageFieldDTO.secret("secretKey", true),
            FileStorageFieldDTO.secret("optionalSecret", false)));
        when(registry.requireDriver("s3")).thenReturn(driver);
        when(registry.open(anyString(), anyString(), anyString(), anyMap())).thenReturn(mock(FileStorage.class));
        when(secrets.encrypt(anyString())).thenAnswer(invocation -> "enc:%s".formatted(invocation.<String>getArgument(0)));
        when(secrets.decryptValues(anyMap())).thenAnswer(invocation -> {
            Map<String, String> encrypted = invocation.getArgument(0);
            var plain = new LinkedHashMap<String, String>();
            encrypted.forEach((key, value) -> plain.put(key, value.substring("enc:".length())));
            return plain;
        });
        when(secrets.merge(anyList(), anySet(), any(), anyMap(), any(), anyBoolean())).thenCallRealMethod();
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void createSplitsPlainAndEncryptedValuesAndIgnoresUndeclaredKeys() {
        var dto = new SysFileStorageCreateDTO();
        dto.setCode("s3-business");
        dto.setName("业务桶");
        dto.setProvider("s3");
        dto.setConfig(Map.of("bucket", " files ", "secretKey", "plain-secret", "unknown", "x"));

        service.create(dto);

        var saved = ArgumentCaptor.forClass(SysFileStorage.class);
        verify(repository).save(saved.capture());
        assertThat(JsonUtils.toStringMap(saved.getValue().getConfig())).containsExactly(Map.entry("bucket", "files"));
        assertThat(JsonUtils.toStringMap(saved.getValue().getSecretConfig()))
            .containsExactly(Map.entry("secretKey", "enc:plain-secret"));
        assertThat(saved.getValue().isEnabled()).isTrue();
        assertThat(saved.getValue().isDefaultStorage()).isFalse();
        verify(registry).open(eq("s3-business"), eq("业务桶"), eq("s3"),
            eq(Map.of("bucket", "files", "secretKey", "plain-secret")));
    }

    @Test
    void createRejectsDuplicateCodes() {
        when(repository.existsByCode("s3-business")).thenReturn(true);
        var dto = new SysFileStorageCreateDTO();
        dto.setCode("s3-business");
        dto.setName("业务桶");
        dto.setProvider("s3");

        assertThatThrownBy(() -> service.create(dto))
            .isInstanceOf(BizException.class)
            .extracting("messageKey").isEqualTo("file.storage.code.exists");
        verify(repository, never()).save(any());
    }

    @Test
    void updateKeepsBlankSecretsClearsListedOnesAndEvictsTheInstance() {
        SysFileStorage existing = storage(1L, "s3-business", false, true);
        existing.setSecretConfig("{\"secretKey\":\"enc:old-secret\",\"optionalSecret\":\"enc:old-optional-secret\"}");
        when(repository.findById(1L)).thenReturn(existing);
        when(repository.update(any())).thenReturn(true);
        var dto = new SysFileStorageUpdateDTO();
        dto.setId(1L);
        dto.setVersion(3);
        dto.setName("改名");
        dto.setConfig(Map.of("bucket", "files", "secretKey", ""));
        dto.setClearedSecrets(List.of("optionalSecret"));

        service.update(dto);

        var updated = ArgumentCaptor.forClass(SysFileStorage.class);
        verify(repository).update(updated.capture());
        assertThat(JsonUtils.toStringMap(updated.getValue().getSecretConfig()))
            .containsExactly(Map.entry("secretKey", "enc:old-secret"));
        assertThat(updated.getValue().getName()).isEqualTo("改名");
        assertThat(updated.getValue().getVersion()).isEqualTo(3);
        assertThat(updated.getValue().getCode()).isNull();
        verify(registry).open(eq("s3-business"), eq("改名"), eq("s3"),
            eq(Map.of("bucket", "files", "secretKey", "old-secret")));
        verify(registry).evict("s3-business");
    }

    @Test
    void updateRejectsStaleVersions() {
        when(repository.findById(1L)).thenReturn(storage(1L, "s3-business", false, true));
        var dto = new SysFileStorageUpdateDTO();
        dto.setId(1L);
        dto.setVersion(2);
        dto.setName("改名");

        assertThatThrownBy(() -> service.update(dto))
            .isInstanceOf(BizException.class)
            .extracting("resultCode").isEqualTo(ResultCode.CONCURRENT_UPDATE);
    }

    @Test
    void defaultStorageCannotBeDisabledOrRemovedAndDisabledStorageCannotBecomeDefault() {
        when(repository.findById(1L)).thenReturn(storage(1L, "local-primary", true, true));
        when(repository.findById(2L)).thenReturn(storage(2L, "archive", false, false));
        when(repository.findByIds(List.of(1L))).thenReturn(List.of(storage(1L, "local-primary", true, true)));
        when(registry.hasDriver("s3")).thenReturn(true);

        assertThatThrownBy(() -> service.updateStatus(1L, 0))
            .extracting("messageKey").isEqualTo("file.storage.default.disable");
        assertThatThrownBy(() -> service.remove(List.of(1L)))
            .extracting("messageKey").isEqualTo("file.storage.default.remove");
        assertThatThrownBy(() -> service.setDefault(2L))
            .extracting("messageKey").isEqualTo("file.storage.default.unavailable");
        assertThatThrownBy(() -> service.updateStatus(2L, 9))
            .extracting("messageKey").isEqualTo("common.status.invalid");
        verify(repository, never()).clearDefault();
    }

    @Test
    void setDefaultMovesTheFlagWithinOneTransaction() {
        when(repository.findById(2L)).thenReturn(storage(2L, "archive", false, true));
        when(registry.hasDriver("s3")).thenReturn(true);
        when(repository.markDefault(2L)).thenReturn(1);

        service.setDefault(2L);

        var order = inOrder(repository);
        order.verify(repository).clearDefault();
        order.verify(repository).markDefault(2L);
    }

    @Test
    void referencedStorageCannotBeRemoved() {
        when(repository.findByIds(List.of(2L))).thenReturn(List.of(storage(2L, "archive", false, true)));
        when(files.existsByStorageCode("archive")).thenReturn(true);

        assertThatThrownBy(() -> service.remove(List.of(2L)))
            .extracting("messageKey").isEqualTo("file.storage.referenced");
        verify(repository, never()).removeByIds(any());
    }

    @Test
    void storageAssignedToTenantsCannotBeRemoved() {
        when(repository.findByIds(List.of(2L))).thenReturn(List.of(storage(2L, "archive", false, true)));
        when(tenants.existsByFileStorageCode("archive")).thenReturn(true);

        assertThatThrownBy(() -> service.remove(List.of(2L)))
            .extracting("messageKey").isEqualTo("file.storage.assigned");
        verify(repository, never()).removeByIds(any());
    }

    @Test
    void connectionTestWritesReadsAndDeletesAProbeWithoutEncrypting() throws IOException {
        FileStorage storage = mock(FileStorage.class);
        when(storage.createKey(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        when(storage.head(anyString())).thenReturn(Optional.of(new FileObjectMetadataDTO(19, "text/plain", null)));
        when(registry.open(anyString(), anyString(), anyString(), anyMap())).thenReturn(storage);
        var dto = new SysFileStorageTestDTO();
        dto.setProvider("s3");
        dto.setConfig(Map.of("bucket", "files", "secretKey", "plain"));

        service.test(dto);

        var key = ArgumentCaptor.forClass(String.class);
        verify(storage).write(key.capture(), any(InputStream.class),
            argThat(metadata -> "text/plain".equals(metadata.contentType())));
        assertThat(key.getValue()).startsWith("panova-probe/");
        verify(storage).delete(key.getValue());
        verify(storage).close();
        verify(secrets, never()).encrypt(anyString());
    }

    @Test
    void connectionFailureDoesNotExposeTheRootCause() throws IOException {
        FileStorage storage = mock(FileStorage.class);
        when(storage.createKey(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        doThrow(new IOException("connection refused")).when(storage)
            .write(anyString(), any(InputStream.class), any(FileObjectMetadataDTO.class));
        when(registry.open(anyString(), anyString(), anyString(), anyMap())).thenReturn(storage);
        var dto = new SysFileStorageTestDTO();
        dto.setProvider("s3");

        assertThatThrownBy(() -> service.test(dto))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> {
                BizException failure = (BizException) ex;
                assertThat(failure.getMessageKey()).isEqualTo("file.storage.test.failed");
                assertThat(failure.getMessageArgs()).isEmpty();
            });
        verify(storage).close();
    }

    @Test
    void tenantWorkspaceCannotManageStorage() {
        WorkspaceTestSupport.enter(7L);

        assertThatThrownBy(service::listDrivers).isInstanceOf(BizException.class);
        verifyNoInteractions(repository);
    }

    private static SysFileStorage storage(Long id, String code, boolean isDefault, boolean enabled) {
        SysFileStorage storage = new SysFileStorage();
        storage.setId(id);
        storage.setCode(code);
        storage.setName(code);
        storage.setProvider("s3");
        storage.setConfig("{}");
        storage.setSecretConfig("{}");
        storage.setIsDefault(isDefault ? 1 : 0);
        storage.setStatus(enabled ? 1 : 0);
        storage.setVersion(3);
        return storage;
    }
}
