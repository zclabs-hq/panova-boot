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

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.modules.system.api.enums.SettingFieldAccess;
import cn.zclabs.panova.modules.system.application.assembler.SysSettingAssembler;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingDefinition;
import cn.zclabs.panova.modules.system.domain.enums.SettingDefinitionType;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysSettingValueRepository;
import cn.zclabs.panova.modules.system.domain.setting.RecycleBinSetting;
import cn.zclabs.panova.modules.system.infrastructure.cache.SettingViewCache;
import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.oauth.OAuthLoginRegistry;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证回收站策略设置的默认值、平台覆盖与租户覆盖合并逻辑
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
class SysRecycleBinSettingTest {

    /**
     * 设置组键
     */
    private static final String KEY = RecycleBinSetting.SETTING_KEY;

    /**
     * Bean Validation 校验器工厂
     */
    private final ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory();

    /**
     * 设置取值仓储替身
     */
    private final SysSettingValueRepository repository = mock(SysSettingValueRepository.class);

    /**
     * 设置定义服务替身
     */
    private final SysSettingDefinitionService definitionService = mock(SysSettingDefinitionService.class);

    /**
     * 被测设置值服务
     */
    private SysSettingValueService service;

    @BeforeEach
    void setUp() {
        SettingViewCache cache = mock(SettingViewCache.class);
        when(cache.getPlatformPolicy(any(), any()))
            .thenAnswer(invocation -> invocation.<Supplier<?>>getArgument(1).get());
        service = new SysSettingValueService(mock(SysFileRepository.class), repository,
            mock(OperationLogRecorder.class, RETURNS_MOCKS), definitionService,
            mock(SysSettingAssembler.class), cache, mock(SecretCipher.class),
            validatorFactory.getValidator(), mock(OAuthLoginRegistry.class), mock(CapabilityRegistry.class));

        when(definitionService.getFieldAccess(SettingDefinitionType.RECYCLE_BIN_POLICY))
            .thenReturn(SettingDefinitionType.RECYCLE_BIN_POLICY.defaultFieldAccess());
        when(definitionService.getRequired(SettingDefinitionType.RECYCLE_BIN_POLICY))
            .thenReturn(SysSettingDefinition.builder()
                .settingKey(KEY)
                .defaultValue(JsonUtils.toJson(RecycleBinSetting.defaultSetting()))
                .build());
    }

    @AfterEach
    void tearDown() {
        validatorFactory.close();
    }

    @Test
    void defaultsToThirtyDaysAndAllowsTenantOverride() {
        when(repository.findValuesByScopeAndKeys(eq(0), eq(0L), eq(Set.of(KEY)))).thenReturn(Map.of());
        assertThat(service.getRecycleBinSetting(null).retentionDays()).isEqualTo(30);
        assertThat(SettingDefinitionType.RECYCLE_BIN_POLICY.defaultFieldAccess())
            .containsEntry("retentionDays", SettingFieldAccess.TENANT_EDITABLE);

        when(repository.findValuesByScopeAndKeys(eq(1), eq(5L), eq(Set.of(KEY))))
            .thenReturn(Map.of(KEY, "{\"retentionDays\":0}"));
        assertThat(service.getRecycleBinSetting(5L).retentionDays()).isZero();
    }
}
