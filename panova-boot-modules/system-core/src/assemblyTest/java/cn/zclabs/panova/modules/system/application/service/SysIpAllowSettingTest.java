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
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.modules.system.api.enums.IpAllowScope;
import cn.zclabs.panova.modules.system.api.enums.SettingFieldAccess;
import cn.zclabs.panova.modules.system.api.enums.SettingScope;
import cn.zclabs.panova.modules.system.application.assembler.SysSettingAssembler;
import cn.zclabs.panova.modules.system.application.dto.setting.SysSettingValueSaveDTO;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingDefinition;
import cn.zclabs.panova.modules.system.domain.enums.SettingDefinitionType;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysSettingValueRepository;
import cn.zclabs.panova.modules.system.domain.setting.IpAllowSetting;
import cn.zclabs.panova.modules.system.domain.setting.IpBlockSetting;
import cn.zclabs.panova.modules.system.domain.setting.RecycleBinSetting;
import cn.zclabs.panova.modules.system.infrastructure.cache.SettingViewCache;
import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.oauth.OAuthLoginRegistry;
import cn.zclabs.panova.modules.system.infrastructure.security.SysWorkspaceIpAllowHook;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证 IP 白名单规则、管理员当前 IP 的保护、工作区隔离和请求拦截
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
class SysIpAllowSettingTest {

    /**
     * 管理员当前客户端 IP
     */
    private static final String ADMIN_IP = "198.51.100.9";

    /**
     * 校验器工厂
     */
    private final ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory();

    /**
     * 设置取值仓储替身
     */
    private SysSettingValueRepository repository;

    /**
     * 设置定义服务替身
     */
    private SysSettingDefinitionService definitionService;

    /**
     * 被测设置服务
     */
    private SysSettingValueService service;

    @BeforeEach
    void setUp() {
        repository = mock(SysSettingValueRepository.class);
        definitionService = mock(SysSettingDefinitionService.class);
        SysSettingDefinition definition = SysSettingDefinition.builder()
            .settingKey(IpAllowSetting.SETTING_KEY)
            .defaultValue(JsonUtils.toJson(IpAllowSetting.defaultSetting()))
            .fieldAccess(JsonUtils.toJson(SettingDefinitionType.IP_ALLOW_POLICY.defaultFieldAccess()))
            .build();
        definition.setVersion(0);
        when(definitionService.getRequired(SettingDefinitionType.IP_ALLOW_POLICY)).thenReturn(definition);
        when(definitionService.getFieldAccess(SettingDefinitionType.IP_ALLOW_POLICY, definition))
            .thenReturn(SettingDefinitionType.IP_ALLOW_POLICY.defaultFieldAccess());
        when(definitionService.getFieldAccess(SettingDefinitionType.IP_ALLOW_POLICY))
            .thenReturn(SettingDefinitionType.IP_ALLOW_POLICY.defaultFieldAccess());

        CapabilityRegistry capabilityRegistry = mock(CapabilityRegistry.class);
        when(capabilityRegistry.hasModule(any())).thenReturn(true);

        RedisClient redis = mock(RedisClient.class);
        when(redis.getVersionPair(any(), any())).thenReturn("0:0");
        service = new SysSettingValueService(mock(SysFileRepository.class), repository,
            mock(OperationLogRecorder.class, RETURNS_MOCKS), definitionService,
            mock(SysSettingAssembler.class),
            new SettingViewCache(redis), mock(SecretCipher.class), validatorFactory.getValidator(),
            mock(OAuthLoginRegistry.class), capabilityRegistry);
        bindClientIp(ADMIN_IP);
        WorkspaceTestSupport.enter(null);
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
        UserContextHolder.clear();
        validatorFactory.close();
    }

    @Test
    void emptyRulesWhenEnabledIsRejected() {
        BizException ex = savePlatformRejected(true, IpAllowScope.LOGIN_ONLY, List.of());

        assertThat(ex.getMessageKey()).isEqualTo("system.setting.ip-allow.rules-required");
    }

    @Test
    void selfNotMatchedWhenEnabledIsRejected() {
        BizException ex = savePlatformRejected(true, IpAllowScope.LOGIN_ONLY,
            List.of(rule("203.0.113.0/24", "上海办公室")));

        assertThat(ex.getMessageKey()).isEqualTo("system.setting.ip-allow.self-not-allowed");
        assertThat(ex.getMessageArgs()).containsExactly(ADMIN_IP);
    }

    @Test
    void duplicateCidrRangeIsRejected() {
        BizException ex = savePlatformRejected(false, IpAllowScope.LOGIN_ONLY,
            List.of(rule("198.51.100.0/24", null), rule("198.51.100.99/24", null)));

        assertThat(ex.getMessageKey()).isEqualTo("system.setting.ip-allow.address-duplicate");
        assertThat(ex.getMessageArgs()).containsExactly("198.51.100.99/24");
    }

    @Test
    void invalidAddressIsRejected() {
        BizException ex = savePlatformRejected(false, IpAllowScope.LOGIN_ONLY,
            List.of(rule("198.51.100.999", null)));

        assertThat(ex.getMessageKey()).isEqualTo("system.setting.ip-allow.address-invalid");
        assertThat(ex.getMessageArgs()).containsExactly("198.51.100.999");
    }

    @Test
    void cidrCoveringAdminIpAllowsSavingPlatformWhitelist() {
        when(repository.findByScope(SettingScope.PLATFORM.getCode(), 0L, IpAllowSetting.SETTING_KEY)).thenReturn(null);
        SysSettingValueSaveDTO saveDTO = buildSaveDTO(true, IpAllowScope.ALL_REQUESTS,
            List.of(rule("198.51.100.0/24", "总部出口")));

        assertThatCode(() -> service.savePlatform(saveDTO)).doesNotThrowAnyException();
        verify(repository).save(any());
    }

    @Test
    void tenantSelfSaveAlsoRejectsSelfLockout() {
        WorkspaceTestSupport.enter(101L);
        when(repository.findByScope(SettingScope.TENANT.getCode(), 101L, IpAllowSetting.SETTING_KEY)).thenReturn(null);
        SysSettingValueSaveDTO saveDTO = buildSaveDTO(true, IpAllowScope.LOGIN_ONLY,
            List.of(rule("10.0.0.1", "其他网段")));

        Throwable thrown = catchThrowable(() -> service.saveTenantSelf(101L, saveDTO));

        assertThat(thrown).isInstanceOf(BizException.class);
        assertThat(((BizException) thrown).getMessageKey()).isEqualTo("system.setting.ip-allow.self-not-allowed");
        verify(repository, never()).save(any());
    }

    @Test
    void platformManagedTenantSaveSkipsAdminSelfLockoutCheck() {
        WorkspaceTestSupport.enter(null);
        when(repository.findByScope(SettingScope.TENANT.getCode(), 101L, IpAllowSetting.SETTING_KEY)).thenReturn(null);
        SysSettingValueSaveDTO saveDTO = buildSaveDTO(true, IpAllowScope.LOGIN_ONLY,
            List.of(rule("10.0.0.1", "租户专属出口")));

        assertThatCode(() -> service.saveTenant(101L, saveDTO)).doesNotThrowAnyException();
        verify(repository).save(any());
    }

    @Test
    void settingValidationAndDefensiveCopyGuardNullRulesAndRetentionBounds() {
        IpAllowSetting setting = new IpAllowSetting(true, IpAllowScope.LOGIN_ONLY,
            Arrays.asList((IpBlockSetting.Rule) null));

        assertThatThrownBy(() -> setting.rules().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThat(validatorFactory.getValidator().validate(setting))
            .extracting(ConstraintViolation::getMessageTemplate)
            .contains("{system.setting.ip-allow.validation.rule.required}");
        assertThat(validatorFactory.getValidator().validate(new RecycleBinSetting(-1)))
            .extracting(ConstraintViolation::getMessageTemplate)
            .contains("{system.setting.recycle-bin.validation.retention-days.range}");
    }

    @Test
    void platformAndTenantWhitelistsAreStrictlyIsolated() {
        IpAllowSetting platformPolicy = new IpAllowSetting(true, IpAllowScope.ALL_REQUESTS,
            List.of(new IpBlockSetting.Rule("198.51.100.0/24", "平台办公网")));
        IpAllowSetting tenantTwoPolicy = new IpAllowSetting(true, IpAllowScope.ALL_REQUESTS,
            List.of(new IpBlockSetting.Rule("203.0.113.10", "租户二出口")));

        when(repository.findValuesByScopeAndKeys(SettingScope.PLATFORM.getCode(), 0L, Set.of(IpAllowSetting.SETTING_KEY)))
            .thenReturn(Map.of(IpAllowSetting.SETTING_KEY, JsonUtils.toJson(platformPolicy)));
        when(repository.findValuesByScopeAndKeys(SettingScope.TENANT.getCode(), 1L, Set.of(IpAllowSetting.SETTING_KEY)))
            .thenReturn(Map.of());
        when(repository.findValuesByScopeAndKeys(SettingScope.TENANT.getCode(), 2L, Set.of(IpAllowSetting.SETTING_KEY)))
            .thenReturn(Map.of(IpAllowSetting.SETTING_KEY, JsonUtils.toJson(tenantTwoPolicy)));

        SysWorkspaceIpAllowHook hook = new SysWorkspaceIpAllowHook(service);

        // 1. 平台白名单拦截非白名单 IP，放行命中 CIDR 的 IP
        Throwable platformBlocked = catchThrowable(() -> hook.assertRequestAllowed(null, "203.0.113.10"));
        assertThat(platformBlocked).isInstanceOf(BizException.class);
        assertThat(((BizException) platformBlocked).getCode()).isEqualTo(ResultCode.FORBIDDEN.getCode());
        assertThat(((BizException) platformBlocked).getMessageKey()).isEqualTo("auth.login.ip-not-allowed");
        assertThatCode(() -> hook.assertRequestAllowed(null, ADMIN_IP)).doesNotThrowAnyException();

        // 2. 租户 1 未配置白名单，不受平台白名单影响
        assertThatCode(() -> hook.assertRequestAllowed(1L, "192.0.2.55")).doesNotThrowAnyException();

        // 3. 租户 2 仅放行自己的白名单 IP，平台 IP 访问租户 2 同样被拒
        Throwable tenantTwoBlocked = catchThrowable(() -> hook.assertRequestAllowed(2L, ADMIN_IP));
        assertThat(tenantTwoBlocked).isInstanceOf(BizException.class);
        assertThat(((BizException) tenantTwoBlocked).getMessageKey()).isEqualTo("auth.login.ip-not-allowed");
        assertThatCode(() -> hook.assertRequestAllowed(2L, "203.0.113.10")).doesNotThrowAnyException();
    }

    @Test
    void loginOnlyScopeDoesNotBlockBusinessRequestsInHook() {
        IpAllowSetting loginOnlyPolicy = new IpAllowSetting(true, IpAllowScope.LOGIN_ONLY,
            List.of(new IpBlockSetting.Rule("198.51.100.0/24", "仅限登录")));
        when(repository.findValuesByScopeAndKeys(eq(SettingScope.PLATFORM.getCode()), eq(0L), eq(Set.of(IpAllowSetting.SETTING_KEY))))
            .thenReturn(Map.of(IpAllowSetting.SETTING_KEY, JsonUtils.toJson(loginOnlyPolicy)));

        SysWorkspaceIpAllowHook hook = new SysWorkspaceIpAllowHook(service);

        assertThatCode(() -> hook.assertRequestAllowed(null, "203.0.113.99")).doesNotThrowAnyException();
    }

    @Test
    void tenantEditableDefaultAccessMatchesPlan() {
        Map<String, SettingFieldAccess> access = SettingDefinitionType.IP_ALLOW_POLICY.defaultFieldAccess();

        assertThat(access).containsEntry("enabled", SettingFieldAccess.TENANT_EDITABLE)
            .containsEntry("scope", SettingFieldAccess.TENANT_EDITABLE)
            .containsEntry("rules", SettingFieldAccess.TENANT_EDITABLE);
    }

    private BizException savePlatformRejected(boolean enabled, IpAllowScope scope, List<Map<String, Object>> rules) {
        SysSettingValueSaveDTO saveDTO = buildSaveDTO(enabled, scope, rules);
        Throwable thrown = catchThrowable(() -> service.savePlatform(saveDTO));
        assertThat(thrown).isInstanceOf(BizException.class);
        verify(repository, never()).save(any());
        verify(repository, never()).update(any());
        return (BizException) thrown;
    }

    private static SysSettingValueSaveDTO buildSaveDTO(boolean enabled, IpAllowScope scope, List<Map<String, Object>> rules) {
        Map<String, Object> value = new HashMap<>();
        value.put("enabled", enabled);
        value.put("scope", scope.name());
        value.put("rules", rules);
        return new SysSettingValueSaveDTO(IpAllowSetting.SETTING_KEY, value, null, null, 0, null, null);
    }

    private static Map<String, Object> rule(String address, String remark) {
        Map<String, Object> rule = new HashMap<>();
        rule.put("address", address);
        rule.put("remark", remark);
        return rule;
    }

    private static void bindClientIp(String ip) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(ip);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }
}
