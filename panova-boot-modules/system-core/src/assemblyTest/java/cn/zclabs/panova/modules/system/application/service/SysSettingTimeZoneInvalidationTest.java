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
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.modules.system.application.assembler.SysSettingAssembler;
import cn.zclabs.panova.modules.system.application.dto.setting.SysSettingValueSaveDTO;
import cn.zclabs.panova.modules.system.api.enums.SettingScope;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingDefinition;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingValue;
import cn.zclabs.panova.modules.system.domain.enums.SettingDefinitionType;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysSettingValueRepository;
import cn.zclabs.panova.modules.system.domain.setting.UserPreferenceSetting;
import cn.zclabs.panova.modules.system.infrastructure.cache.SettingViewCache;
import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.oauth.OAuthLoginRegistry;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 默认时区变化时，提交后让设置视图缓存失效并递增设置版本；用户上下文缓存按设置版本核对，随之失效
 * 并发修改未写入时不登记失效
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-08
 */
class SysSettingTimeZoneInvalidationTest {

    /** 测试租户 ID */
    private static final long TENANT_ID = 9L;

    /** 设置值仓储替身 */
    private SysSettingValueRepository repository;
    /** 设置定义服务替身 */
    private SysSettingDefinitionService definitionService;
    /** 设置视图缓存替身 */
    private SettingViewCache settingViewCache;
    /** 被测应用服务 */
    private SysSettingValueService service;
    /** 记录缓存更新与事务回调的执行顺序 */
    private List<String> events;

    /**
     * 组装不访问数据库的设置服务，把当前线程设成平台后台，并把设置缓存失效登记成可观察的提交回调
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @BeforeEach
    void setUp() {
        repository = mock(SysSettingValueRepository.class);
        definitionService = mock(SysSettingDefinitionService.class);
        settingViewCache = mock(SettingViewCache.class);
        Validator validator = mock(Validator.class);
        service = new SysSettingValueService(mock(SysFileRepository.class), repository,
            mock(OperationLogRecorder.class, RETURNS_MOCKS),
            definitionService, mock(SysSettingAssembler.class), settingViewCache, mock(SecretCipher.class),
            validator, mock(OAuthLoginRegistry.class), mock(CapabilityRegistry.class));
        events = new ArrayList<>();
        when(validator.validate(any())).thenReturn(Set.of());
        when(repository.update(any())).thenReturn(true);
        when(repository.updateAll(any())).thenReturn(true);
        SysSettingDefinition definition = SysSettingDefinition.builder()
            .settingKey(UserPreferenceSetting.SETTING_KEY)
            .build();
        definition.setVersion(0);
        when(definitionService.getRequired(SettingDefinitionType.USER_PREFERENCE)).thenReturn(definition);
        when(definitionService.getFieldAccess(SettingDefinitionType.USER_PREFERENCE, definition))
            .thenReturn(SettingDefinitionType.USER_PREFERENCE.defaultFieldAccess());
        when(definitionService.getFieldAccess(SettingDefinitionType.USER_PREFERENCE))
            .thenReturn(SettingDefinitionType.USER_PREFERENCE.defaultFieldAccess());
        doAnswer(invocation -> {
            AfterCommitAction.run(() -> events.add("setting"));
            return null;
        }).when(settingViewCache).evictAllAfterCommit();
        doAnswer(invocation -> {
            AfterCommitAction.run(() -> events.add("setting-tenant"));
            return null;
        }).when(settingViewCache).evictTenantAfterCommit(anyLong());
        WorkspaceTestSupport.enter(null);
    }

    /**
     * 清掉手动打开的事务线程状态和平台后台
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clear();
        UserContextHolder.clear();
    }

    /**
     * 平台默认时区从东京改成上海时，提交后才让全部设置缓存失效，设置版本随之递增
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @Test
    void platformTimeZoneChangeInvalidatesSettingVersion() {
        when(repository.findByScope(any(), any(), any())).thenReturn(stored("{\"timeZone\":\"Asia/Tokyo\"}"));
        beginTransaction();
        service.savePlatform(new SysSettingValueSaveDTO(
            UserPreferenceSetting.SETTING_KEY, preference("light", "Asia/Shanghai"), 3L, 0, 0, null, null));
        assertEquals(List.of(), events);
        commit();
        assertEquals(List.of("setting"), events);
    }

    /**
     * 租户覆盖里原来没有时区，显式写成上海后同样让该租户的设置缓存失效
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @Test
    void inheritedTokyoToExplicitShanghaiInvalidatesSettingVersion() {
        when(repository.findByScope(SettingScope.PLATFORM.getCode(), 0L, UserPreferenceSetting.SETTING_KEY)).thenReturn(null);
        when(repository.findByScope(SettingScope.TENANT.getCode(), TENANT_ID, UserPreferenceSetting.SETTING_KEY))
            .thenReturn(stored("{\"themeMode\":\"light\"}"));
        beginTransaction();
        service.saveTenantSelf(TENANT_ID, new SysSettingValueSaveDTO(
            UserPreferenceSetting.SETTING_KEY, preference("light", "Asia/Shanghai"), 3L, 0, 0, null, null));
        commit();
        assertEquals(List.of("setting-tenant"), events);
    }

    /**
     * 设置记录被并发修改、更新未写入时报错，不登记任何缓存失效
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @Test
    void concurrentUpdateFailsWithoutEviction() {
        when(repository.findByScope(any(), any(), any())).thenReturn(stored("{\"timeZone\":\"Asia/Tokyo\"}"));
        when(repository.update(any())).thenReturn(false);
        beginTransaction();
        SysSettingValueSaveDTO saveDTO = new SysSettingValueSaveDTO(
            UserPreferenceSetting.SETTING_KEY, preference("light", "Asia/Shanghai"), 3L, 0, 0, null, null);

        BizException ex = assertThrows(BizException.class, () -> service.savePlatform(saveDTO));

        assertEquals(ResultCode.CONCURRENT_UPDATE, ex.getResultCode());
        assertEquals(List.of(), TransactionSynchronizationManager.getSynchronizations());
        verify(settingViewCache, never()).evictAllAfterCommit();
    }

    /**
     * 删掉租户整组覆盖后，提交后让该租户的设置缓存失效
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @Test
    void removeTenantValueInvalidatesSettingVersion() {
        when(repository.findByScope(SettingScope.PLATFORM.getCode(), 0L, UserPreferenceSetting.SETTING_KEY)).thenReturn(null);
        when(repository.findByScope(SettingScope.TENANT.getCode(), TENANT_ID, UserPreferenceSetting.SETTING_KEY))
            .thenReturn(stored("{\"themeMode\":\"light\"}"));
        when(repository.removeByIdAndVersion(3L, 0)).thenReturn(true);
        beginTransaction();
        service.removeTenantValue(TENANT_ID, UserPreferenceSetting.SETTING_KEY, 3L, 0);
        commit();
        assertEquals(List.of("setting-tenant"), events);
    }

    /**
     * 租户自己恢复继承、过滤掉时区后，提交后让该租户的设置缓存失效
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @Test
    void removeTenantSelfValueInvalidatesSettingVersion() {
        when(repository.findByScope(any(), any(), any())).thenReturn(stored("{\"themeMode\":\"light\",\"timeZone\":\"Asia/Tokyo\"}"));
        when(repository.removeByIdAndVersion(3L, 0)).thenReturn(true);
        beginTransaction();
        service.removeTenantSelfValue(TENANT_ID, UserPreferenceSetting.SETTING_KEY, 3L, 0);
        commit();
        assertEquals(List.of("setting-tenant"), events);
    }

    /**
     * 批量删除时区字段后，提交后让全部设置缓存失效
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @Test
    void removeTenantFieldsInvalidatesSettingVersion() {
        when(repository.findTenantValuesByKey(UserPreferenceSetting.SETTING_KEY))
            .thenReturn(List.of(stored("{\"themeMode\":\"light\",\"timeZone\":\"Asia/Tokyo\"}")));
        beginTransaction();
        service.removeTenantFields(SettingDefinitionType.USER_PREFERENCE, List.of("timeZone"));
        commit();
        assertEquals(List.of("setting"), events);
    }

    /**
     * 打开一个尚未提交的事务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static void beginTransaction() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
    }

    /**
     * 按登记顺序执行提交回调
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static void commit() {
        List<TransactionSynchronization> synchronizations = List.copyOf(TransactionSynchronizationManager.getSynchronizations());
        synchronizations.forEach(TransactionSynchronization::afterCommit);
    }

    /**
     * 构造一条已有设置值，供比较时区原文
     *
     * @param json 保存前的设置 JSON
     * @return {@link SysSettingValue} 带主键的设置值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static SysSettingValue stored(String json) {
        SysSettingValue value = SysSettingValue.ofTenant(TENANT_ID, UserPreferenceSetting.SETTING_KEY, json);
        value.setId(3L);
        value.setVersion(0);
        return value;
    }

    /**
     * 用默认偏好补齐其余字段，只替换本次要比较的主题和时区
     *
     * @param themeMode 主题
     * @param timeZone  地区时区标识
     * @return {@link Map} 设置保存请求里的字段对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> preference(String themeMode, String timeZone) {
        UserPreferenceSetting base = UserPreferenceSetting.defaultSetting();
        UserPreferenceSetting value = new UserPreferenceSetting(themeMode, base.colorScheme(), base.grayscale(), base.colorWeak(),
            base.appSize(), base.fontFamily(), base.fontWeightMode(), base.radius(), base.layout(), base.navMode(), base.headerFullWidth(), base.sidebarWidth(), base.sidebarDark(), base.headerDark(),
            base.locale(), base.searchVisible(), base.multiTabVisible(),
            base.multiTabDraggable(), base.multiTabMiddleClose(), base.multiTabMode(),
            base.multiTabGrouped(), base.multiTabNumbered(), timeZone);
        return JsonUtils.convertValue(value, Map.class);
    }
}
