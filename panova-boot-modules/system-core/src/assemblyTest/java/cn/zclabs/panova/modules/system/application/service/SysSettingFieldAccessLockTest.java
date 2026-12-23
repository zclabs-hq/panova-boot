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

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.application.assembler.SysSettingDefinitionAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.setting.SysSettingFieldAccessSaveDTO;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingDefinition;
import cn.zclabs.panova.modules.system.api.enums.SettingFieldAccess;
import cn.zclabs.panova.modules.system.domain.repository.SysSettingDefinitionRepository;
import cn.zclabs.panova.modules.system.domain.enums.SettingDefinitionType;
import cn.zclabs.panova.modules.system.infrastructure.cache.SettingViewCache;
import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 访问级别锁定的设置字段：密码策略只在平台级生效，租户只读，平台不能放开
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
class SysSettingFieldAccessLockTest {

    /** 密码策略设置组 */
    private static final SettingDefinitionType PASSWORD = SettingDefinitionType.PASSWORD_POLICY;

    @Test
    void lockedFieldIgnoresStoredAccess() {
        Map<String, SettingFieldAccess> stored = new LinkedHashMap<>();
        PASSWORD.getFields().forEach(field -> stored.put(field.fieldKey(), SettingFieldAccess.TENANT_EDITABLE));
        SysSettingDefinition definition = SysSettingDefinition.builder()
            .settingKey(PASSWORD.getSettingKey())
            .fieldAccess(JsonUtils.toJson(stored))
            .build();
        SysSettingDefinitionService service = new SysSettingDefinitionService(mock(SysSettingDefinitionRepository.class),
            new SysSettingDefinitionAssemblerImpl(), mock(CapabilityRegistry.class), List.of());

        Map<String, SettingFieldAccess> access = service.getFieldAccess(PASSWORD, definition);

        assertThat(access.values()).containsOnly(SettingFieldAccess.TENANT_READ_ONLY);
    }

    @Test
    void rejectsOpeningLockedFieldToTenant() {
        SysSettingDefinitionService definitions = mock(SysSettingDefinitionService.class);
        SysSettingFieldAccessService service = new SysSettingFieldAccessService(
            definitions, mock(SysSettingValueService.class), mock(OperationLogRecorder.class, RETURNS_MOCKS),
            mock(SettingViewCache.class), mock(CapabilityRegistry.class));
        Map<String, SettingFieldAccess> access = new LinkedHashMap<>(PASSWORD.defaultFieldAccess());
        access.put("minLength", SettingFieldAccess.TENANT_EDITABLE);
        SysSettingFieldAccessSaveDTO saveDTO = new SysSettingFieldAccessSaveDTO(
            List.of(new SysSettingFieldAccessSaveDTO.Entry(PASSWORD.getSettingKey(), access, 0)));

        assertThatThrownBy(() -> service.updateFieldAccess(saveDTO)).isInstanceOf(BizException.class);
        verify(definitions, never()).updateFieldAccess(any(), any(), any());
    }
}
