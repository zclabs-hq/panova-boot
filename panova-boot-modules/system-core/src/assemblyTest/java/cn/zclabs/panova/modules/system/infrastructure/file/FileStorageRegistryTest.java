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
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.modules.system.application.assembler.SysFileStorageAssemblerImpl;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileStorageOptionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysFileStorage;
import cn.zclabs.panova.modules.system.domain.repository.SysFileStorageRepository;
import cn.zclabs.panova.plugins.file.storage.api.FileStorage;
import cn.zclabs.panova.plugins.file.storage.api.FileStorageDriver;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileStorageConfigDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.*;

/**
 * 存储注册表：按配置创建、缓存、刷新和关闭实例
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-02
 */
class FileStorageRegistryTest {

    /** 存储配置仓储替身 */
    private final SysFileStorageRepository repository = mock(SysFileStorageRepository.class);

    /** 密钥解密替身 */
    private final SecretCipher secrets = mock(SecretCipher.class);

    /** 本地驱动替身 */
    private final FileStorageDriver driver = mock(FileStorageDriver.class);

    /** 被测注册表 */
    private FileStorageRegistry registry;

    @BeforeEach
    void setUp() {
        when(driver.provider()).thenReturn("local");
    }

    @AfterEach
    void tearDown() {
        if (registry != null) {
            registry.destroy();
        }
    }

    @Test
    void instancesAreBuiltOnceWithDecryptedSecretsAndReusedUntilEvicted() {
        SysFileStorage row = row("remote-business", "remote", true);
        row.setConfig("{\"bucket\":\"files\"}");
        row.setSecretConfig("{\"secretKey\":\"v1:cipher\"}");
        when(repository.findByCode("remote-business")).thenReturn(row);
        when(secrets.decryptValues(Map.of("secretKey", "v1:cipher"))).thenReturn(Map.of("secretKey", "plain"));
        FileStorage first = mock(FileStorage.class);
        FileStorage second = mock(FileStorage.class);
        FileStorageDriver remote = driver("remote");
        when(remote.create(eq("remote-business"), eq("remote-business"), any())).thenReturn(first, second);
        registry = new FileStorageRegistry(List.of(remote), repository, secrets, new SysFileStorageAssemblerImpl());

        assertThat(registry.get("remote-business")).isSameAs(first);
        assertThat(registry.get("remote-business")).isSameAs(first);
        var config = ArgumentCaptor.forClass(FileStorageConfigDTO.class);
        verify(remote).create(eq("remote-business"), eq("remote-business"), config.capture());
        assertThat(config.getValue().values()).containsEntry("bucket", "files").containsEntry("secretKey", "plain");
        verify(repository, times(1)).findByCode("remote-business");

        row.setVersion(1);
        registry.evict("remote-business");
        assertThat(registry.get("remote-business")).isSameAs(second);
        verify(first, never()).close();

        registry.destroy();
        verify(first).close();
        verify(second).close();
        registry = null;
    }

    @Test
    void disabledStorageServesExistingFilesButRejectsUploads() {
        when(repository.findByCode("archive")).thenReturn(row("archive", "local", false));
        FileStorage storage = mock(FileStorage.class);
        when(driver.create(anyString(), anyString(), any())).thenReturn(storage);
        registry = new FileStorageRegistry(List.of(driver), repository, secrets, new SysFileStorageAssemblerImpl());

        assertThat(registry.get("archive")).isSameAs(storage);
        assertThatThrownBy(() -> registry.getUploadable("archive"))
            .isInstanceOf(BizException.class)
            .extracting("messageKey").isEqualTo("file.storage.disabled");
    }

    @Test
    void defaultStorageMustBeConfiguredAndEnabled() {
        registry = new FileStorageRegistry(List.of(driver), repository, secrets, new SysFileStorageAssemblerImpl());
        assertThatThrownBy(() -> registry.getDefault())
            .isInstanceOf(BizException.class)
            .extracting("messageKey").isEqualTo("file.storage.default.missing");

        SysFileStorage row = row("local-primary", "local", true);
        when(repository.findDefault()).thenReturn(row);
        when(repository.findByCode("local-primary")).thenReturn(row);
        FileStorage storage = mock(FileStorage.class);
        when(driver.create(anyString(), anyString(), any())).thenReturn(storage);
        assertThat(registry.getDefault()).isSameAs(storage);
    }

    @Test
    void missingRowsOrDriversAreUnavailableWithoutFallingBack() {
        when(repository.findByCode("orphan")).thenReturn(row("orphan", "aliyun-oss", true));
        registry = new FileStorageRegistry(List.of(driver), repository, secrets, new SysFileStorageAssemblerImpl());

        for (String code : new String[]{"missing", "orphan", null}) {
            assertThatThrownBy(() -> registry.get(code))
                .isInstanceOf(BizException.class)
                .extracting("messageKey").isEqualTo("file.storage.unavailable");
        }
        assertThat(registry.hasDriver("local")).isTrue();
        assertThat(registry.hasDriver("aliyun-oss")).isFalse();
        assertThatThrownBy(() -> registry.requireDriver("aliyun-oss"))
            .isInstanceOf(BizException.class)
            .extracting("messageKey").isEqualTo("file.storage.provider.unavailable");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void missingProviderAsksTheUserToSelectADriver(String provider) {
        registry = new FileStorageRegistry(List.of(driver), repository, secrets, new SysFileStorageAssemblerImpl());

        assertThatThrownBy(() -> registry.requireDriver(provider))
            .isInstanceOf(BizException.class)
            .extracting("messageKey").isEqualTo("file.storage.provider.required");
    }

    @Test
    void duplicateDriversAreRejected() {
        FileStorageDriver duplicate = driver("local");
        assertThatThrownBy(() -> new FileStorageRegistry(List.of(driver, duplicate), repository, secrets,
            new SysFileStorageAssemblerImpl()))
            .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void optionsListEveryStorageAndMarkUnavailableOnesAsNotShareable() {
        SysFileStorage local = row("local-primary", "local", true);
        SysFileStorage orphan = row("orphan", "aliyun-oss", true);
        when(repository.findAll()).thenReturn(List.of(local, orphan));
        when(repository.findByCode("local-primary")).thenReturn(local);
        when(repository.findByCode("orphan")).thenReturn(orphan);
        FileStorage storage = mock(FileStorage.class);
        when(storage.maxShareSeconds()).thenReturn(7200L);
        when(driver.create(anyString(), anyString(), any())).thenReturn(storage);
        registry = new FileStorageRegistry(List.of(driver), repository, secrets, new SysFileStorageAssemblerImpl());

        assertThat(registry.listOptions(3600))
            .extracting(SysFileStorageOptionVO::code, SysFileStorageOptionVO::enabled, SysFileStorageOptionVO::supportsSharing,
                SysFileStorageOptionVO::maxShareSeconds)
            .containsExactly(
                tuple("local-primary", true, true, 3600L),
                tuple("orphan", true, false, 0L));
    }

    @Test
    void openCreatesAnUncachedInstanceForValidation() {
        FileStorage storage = mock(FileStorage.class);
        when(driver.create(anyString(), anyString(), any())).thenReturn(storage);
        registry = new FileStorageRegistry(List.of(driver), repository, secrets, new SysFileStorageAssemblerImpl());

        assertThat(registry.open("new", "新存储", "local", Map.of("directory", "a"))).isSameAs(storage);
        verifyNoInteractions(repository);
    }

    @ParameterizedTest
    @CsvSource({
        "local, directory, common.field.invalid, 「子目录」的内容不正确, \"Subdirectory\" is not valid"
    })
    void configurationErrorsUseFormLabelsInBothLanguages(String provider, String key, String messageKey,
                                                         String chinese, String english) {
        FileStorageDriver storageDriver = driver(provider);
        BizException original = BizException.i18n(messageKey, key);
        when(storageDriver.create(anyString(), anyString(), any())).thenThrow(original);
        registry = new FileStorageRegistry(List.of(storageDriver), repository, secrets, new SysFileStorageAssemblerImpl());
        var messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);

        assertThatThrownBy(() -> registry.open("new", "新存储", provider, Map.of()))
            .isInstanceOf(BizException.class)
            .hasCause(original)
            .satisfies(error -> {
                var failure = (BizException) error;
                assertThat(messages.getMessage(failure.getMessageKey(), failure.getMessageArgs(), Locale.SIMPLIFIED_CHINESE))
                    .isEqualTo(chinese);
                assertThat(messages.getMessage(failure.getMessageKey(), failure.getMessageArgs(), Locale.US))
                    .isEqualTo(english);
            });
    }

    @Test
    void unrelatedDriverErrorsAreNotRewritten() {
        BizException original = BizException.i18n("common.secret.unavailable");
        when(driver.create(anyString(), anyString(), any())).thenThrow(original);
        registry = new FileStorageRegistry(List.of(driver), repository, secrets, new SysFileStorageAssemblerImpl());

        assertThatThrownBy(() -> registry.open("new", "新存储", "local", Map.of())).isSameAs(original);
    }

    private FileStorageDriver driver(String provider) {
        FileStorageDriver mock = mock(FileStorageDriver.class);
        when(mock.provider()).thenReturn(provider);
        return mock;
    }

    private static SysFileStorage row(String code, String provider, boolean enabled) {
        SysFileStorage row = new SysFileStorage();
        row.setCode(code);
        row.setName(code);
        row.setProvider(provider);
        row.setConfig("{}");
        row.setStatus(enabled ? 1 : 0);
        row.setIsDefault(0);
        row.setVersion(0);
        return row;
    }
}
