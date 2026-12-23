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
import cn.zclabs.panova.common.enums.OperationType;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.OperationLogTestSupport;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.modules.system.application.assembler.SysSettingAssembler;
import cn.zclabs.panova.modules.system.application.dto.setting.SysSettingValueSaveDTO;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingDefinition;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingValue;
import cn.zclabs.panova.modules.system.domain.enums.SettingDefinitionType;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysSettingValueRepository;
import cn.zclabs.panova.modules.system.domain.setting.MessageSetting;
import cn.zclabs.panova.modules.system.infrastructure.cache.SettingViewCache;
import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.oauth.OAuthLoginRegistry;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import tools.jackson.databind.node.ObjectNode;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 保存系统设置时只在取值实际变化后记录操作日志，较小的长整型数字不能被误判为修改
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class SysSettingValueOperationLogTest {

    /**
     * 已保存的消息设置，邮件 Logo 文件 ID 是较小的长整型数字
     */
    private static final String STORED = """
        {"accessUrl":"","emailLogoFileId":5,"emailCompanyName":"Panova","emailFooter":"",\
        "attachmentMaxCount":5,"attachmentMaxTotalMb":10,"deliveryRetentionDays":0,"tenantExpiryReminderDays":[7,1]}""";

    /** 设置值仓储替身 */
    private SysSettingValueRepository repository;

    /** 接收操作日志的分发器 */
    private LogDispatcher dispatcher;

    /** 被测应用服务，操作日志使用真实记录器 */
    private SysSettingValueService service;

    @BeforeEach
    void setUp() {
        repository = mock(SysSettingValueRepository.class);
        dispatcher = mock(LogDispatcher.class);
        SysSettingDefinitionService definitionService = mock(SysSettingDefinitionService.class);
        SysSettingDefinition definition = SysSettingDefinition.builder()
            .settingKey(MessageSetting.SETTING_KEY)
            .build();
        definition.setVersion(0);
        when(definitionService.getRequired(SettingDefinitionType.MESSAGE_POLICY)).thenReturn(definition);
        service = new SysSettingValueService(mock(SysFileRepository.class), repository,
            OperationLogTestSupport.recorder(dispatcher), definitionService,
            mock(SysSettingAssembler.class),
            mock(SettingViewCache.class), mock(SecretCipher.class), mock(Validator.class),
            mock(OAuthLoginRegistry.class), mock(CapabilityRegistry.class));
        SysSettingValue stored = SysSettingValue.ofPlatform(MessageSetting.SETTING_KEY, STORED);
        stored.setId(3L);
        stored.setVersion(0);
        when(repository.findByScope(any(), any(), any())).thenReturn(stored);
        when(repository.update(any())).thenReturn(true);
        WorkspaceTestSupport.enter(null);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void savingTheSameValueIsNotRecorded() {
        service.savePlatform(new SysSettingValueSaveDTO(MessageSetting.SETTING_KEY, message("Panova"), 3L, 0, 0, null, null));

        verify(repository).update(any());
        verifyNoInteractions(dispatcher);
    }

    @Test
    void changedValueIsRecordedAsUpdate() {
        service.savePlatform(new SysSettingValueSaveDTO(MessageSetting.SETTING_KEY, message("Panova 科技"), 3L, 0, 0, null, null));

        assertThat(OperationLogTestSupport.dispatched(dispatcher)).singleElement().satisfies(event -> {
            assertThat(event.operationType()).isEqualTo(OperationType.UPDATE);
            assertThat(event.bizId()).isEqualTo("3");
            assertThat(event.bizNo()).isEqualTo(MessageSetting.SETTING_KEY);
            assertThat(event.content()).isEqualTo("修改系统设置");
        });
    }

    @Test
    void serializationFailureDoesNotWriteOrRecord() {
        try (MockedStatic<JsonUtils> json = mockStatic(JsonUtils.class, CALLS_REAL_METHODS)) {
            json.when(() -> JsonUtils.toJson(any(ObjectNode.class))).thenReturn(null);

            assertThatThrownBy(() -> service.savePlatform(
                new SysSettingValueSaveDTO(MessageSetting.SETTING_KEY, message("Panova"), 3L, 0, 0, null, null)))
                .isInstanceOf(IllegalStateException.class);
            verify(repository, never()).update(any());
            verifyNoInteractions(dispatcher);
        }
    }

    /**
     * 构造与已保存设置只差公司名称的提交值
     *
     * @param companyName 邮件页眉的公司名称
     * @return {@link Map} 设置保存请求里的字段对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static Map<String, Object> message(String companyName) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("accessUrl", "");
        value.put("emailLogoFileId", 5L);
        value.put("emailCompanyName", companyName);
        value.put("emailFooter", "");
        value.put("attachmentMaxCount", 5);
        value.put("attachmentMaxTotalMb", 10);
        value.put("deliveryRetentionDays", 0);
        value.put("tenantExpiryReminderDays", java.util.List.of(7, 1));
        return value;
    }
}
