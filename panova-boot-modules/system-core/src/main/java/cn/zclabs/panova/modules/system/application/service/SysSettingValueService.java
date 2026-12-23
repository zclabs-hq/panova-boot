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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.infrastructure.security.session.UserContextSettingProvider;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.infrastructure.web.IpUtils;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.api.enums.LoginDevice;
import cn.zclabs.panova.modules.system.api.enums.SettingFieldAccess;
import cn.zclabs.panova.modules.system.api.enums.SettingScope;
import cn.zclabs.panova.modules.system.api.setting.spi.PlatformSetting;
import cn.zclabs.panova.modules.system.application.assembler.SysSettingAssembler;
import cn.zclabs.panova.modules.system.application.dto.setting.SysSettingValueSaveDTO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingCopyrightVO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingViewVO;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingDefinition;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingValue;
import cn.zclabs.panova.modules.system.domain.enums.SettingDefinitionType;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysSettingValueRepository;
import cn.zclabs.panova.modules.system.domain.setting.*;
import cn.zclabs.panova.modules.system.infrastructure.cache.SettingViewCache;
import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.oauth.OAuthLoginRegistry;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.PropertyKey;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.time.Duration;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * 处理设置的生效值和字段级保存权限，按定义默认、平台、租户顺序合并
 * 租户仅可覆盖 {@link SettingFieldAccess} 允许修改的字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class SysSettingValueService implements UserContextSettingProvider {

    /**
     * 消息设置中邮件 Logo 文件 ID 的字段名
     */
    private static final String MESSAGE_EMAIL_LOGO_FIELD = "emailLogoFileId";

    private final SysFileRepository sysFileRepository;
    private final SysSettingValueRepository sysSettingValueRepository;

    private final OperationLogRecorder operationLog;

    private final SysSettingDefinitionService sysSettingDefinitionService;

    private final SysSettingAssembler sysSettingAssembler;

    private final SettingViewCache settingViewCache;
    private final SecretCipher secretCipher;

    private final Validator validator;

    private final OAuthLoginRegistry oauthLoginRegistry;
    private final CapabilityRegistry capabilityRegistry;

    /**
     * 获取平台全局设置；设置页结果走本地缓存，写路径在事务提交后再清缓存
     *
     * @return {@link SysSettingViewVO} 平台强类型设置结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public SysSettingViewVO getPlatformSettings() {
        return settingViewCache.getPlatform(() -> loadPlatformSettings(false));
    }

    /**
     * 管理端读取平台设置：始终从同一次数据库快照组装生效值与 editMeta，不写入运行时缓存
     *
     * @return {@link SysSettingViewVO} 带 editMeta 的平台设置结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @Transactional(readOnly = true, rollbackFor = Exception.class)
    public SysSettingViewVO getPlatformSettingsForEdit() {
        return loadPlatformSettings(true);
    }

    /**
     * 读取平台值与启用定义并组装设置视图，仅管理端查询附带 editMeta（不写入缓存）
     *
     * @param includeEditMeta 是否附带乐观锁编辑元数据
     * @return {@link SysSettingViewVO} 平台强类型设置结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private SysSettingViewVO loadPlatformSettings(boolean includeEditMeta) {
        // 1. 批量读取当前已装配模块可用的平台保存值及启用定义
        List<SettingDefinitionType> availableTypes = SettingDefinitionType.availableTypes(capabilityRegistry::hasModule);
        Set<String> settingKeys = availableTypes.stream()
            .map(SettingDefinitionType::getSettingKey)
            .collect(Collectors.toUnmodifiableSet());
        Map<String, SysSettingValue> platformRows = sysSettingValueRepository.findByScopeAndKeys(
            SettingScope.PLATFORM.getCode(), SysSettingValue.PLATFORM_SCOPE_ID, settingKeys);
        Map<SettingDefinitionType, SysSettingDefinition> definitions = sysSettingDefinitionService.getRequiredRegistered();

        // 2. 以定义表默认值为基础，逐组应用平台保存值
        Map<SettingDefinitionType, ObjectNode> effectiveValues = new EnumMap<>(SettingDefinitionType.class);
        List<SysSettingViewVO.Field> fields = new ArrayList<>();
        Map<String, SysSettingViewVO.SettingEditMetaVO> editMeta = includeEditMeta ? new LinkedHashMap<>() : null;
        for (SettingDefinitionType type : availableTypes) {
            SysSettingDefinition definition = definitions.get(type);
            SysSettingValue row = platformRows.get(type.getSettingKey());
            ObjectNode effective = JsonUtils.mergeObjectNodes(definition.getDefaultValue(),
                row == null ? null : row.getSettingValue());
            appendFieldStates(type, effective, null, sysSettingDefinitionService.getFieldAccess(type, definition), fields,
                _ -> true, _ -> true);
            effectiveValues.put(type, effective);
            if (editMeta != null) {
                editMeta.put(type.getSettingKey(), new SysSettingViewVO.SettingEditMetaVO(
                    row == null ? null : row.getId(),
                    row == null ? null : row.getVersion(),
                    definition.getVersion(),
                    null,
                    null));
            }
        }

        // 3. 组装扩展设置组（管理端编辑元数据直接查库，运行时沿用缓存）
        List<PlatformSetting<?>> extSettings = sysSettingDefinitionService.platformSettings();
        Set<String> extKeys = includeEditMeta && !extSettings.isEmpty()
            ? extSettings.stream().map(PlatformSetting::key).collect(Collectors.toUnmodifiableSet())
            : Set.of();
        Map<String, SysSettingValue> extRows = !extKeys.isEmpty()
            ? sysSettingValueRepository.findByScopeAndKeys(SettingScope.PLATFORM.getCode(),
            SysSettingValue.PLATFORM_SCOPE_ID, extKeys)
            : Map.of();
        Map<String, SysSettingDefinition> extDefs = !extKeys.isEmpty()
            ? sysSettingDefinitionService.mapByKeys(extKeys)
            : Map.of();

        Map<String, ObjectNode> extensions = new LinkedHashMap<>();
        for (PlatformSetting<?> setting : extSettings) {
            ObjectNode effective;
            if (includeEditMeta) {
                SysSettingValue row = extRows.get(setting.key());
                effective = JsonUtils.mergeObjectNodes(JsonUtils.toJson(setting.defaults()),
                    row == null ? null : row.getSettingValue());
                // 校验反序列化合法性
                readValue(effective, setting.type(), setting.key());
                SysSettingDefinition def = extDefs.get(setting.key());
                editMeta.put(setting.key(), new SysSettingViewVO.SettingEditMetaVO(
                    row == null ? null : row.getId(),
                    row == null ? null : row.getVersion(),
                    def == null || def.isDisabled() ? null : def.getVersion(),
                    null,
                    null));
            } else {
                Object value = getPlatformSetting(setting.key(), setting.type());
                effective = JsonUtils.requireObjectNode(value);
            }
            extensions.put(setting.key(), effective);
            for (var field : setting.type().getRecordComponents()) {
                fields.add(SysSettingViewVO.Field.builder()
                    .settingKey(setting.key()).fieldKey(field.getName()).access(SettingFieldAccess.PLATFORM_ONLY)
                    .visible(true).editable(true).source(SettingScope.PLATFORM.getCode()).build());
            }
        }
        return buildView(effectiveValues, fields, extensions, editMeta);
    }

    /**
     * 获取平台版权信息，供登录页等无鉴权场景展示；只读平台生效值，不涉及租户
     *
     * @return {@link SysSettingCopyrightVO} 平台版权展示结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public SysSettingCopyrightVO getPlatformCopyright() {
        SystemAppearanceSetting appearance = loadPlatformValue(SettingDefinitionType.SYSTEM_APPEARANCE, SystemAppearanceSetting.class);
        return sysSettingAssembler.toCopyrightVO(appearance);
    }

    /**
     * 获取平台管理员维护指定租户时看到的强类型设置
     *
     * @param tenantId 租户 ID
     * @return {@link SysSettingViewVO} 租户强类型设置结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Transactional(readOnly = true, rollbackFor = Exception.class)
    public SysSettingViewVO getTenantSettings(Long tenantId) {
        requireTenantId(tenantId);
        return getTenantSettings(tenantId, false, true);
    }

    /**
     * 获取租户管理员自助维护时看到的强类型设置；设置页结果走本地缓存，写路径在事务提交后再清缓存
     *
     * @param tenantId 当前租户 ID
     * @return {@link SysSettingViewVO} 租户强类型设置结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public SysSettingViewVO getTenantSelfSettings(Long tenantId) {
        requireTenantId(tenantId);
        return settingViewCache.getTenantSelf(tenantId, () -> getTenantSettings(tenantId, true, false));
    }

    /**
     * 管理端读取租户自助设置：从同一次真实数据库快照组装值与 editMeta，不写入运行时缓存
     *
     * @param tenantId 当前租户 ID
     * @return {@link SysSettingViewVO} 带 editMeta 的租户设置结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @Transactional(readOnly = true, rollbackFor = Exception.class)
    public SysSettingViewVO getTenantSelfSettingsForEdit(Long tenantId) {
        requireTenantId(tenantId);
        return getTenantSettings(tenantId, true, true);
    }

    /**
     * 保存平台设置组；写入提交后设置缓存的共享版本号加一，所有节点的设置视图和安全策略缓存随之失效
     *
     * @param saveDTO 设置组保存请求
     * @return {@link Long} 设置值 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public Long savePlatform(SysSettingValueSaveDTO saveDTO) {
        Optional<PlatformSetting<?>> setting = sysSettingDefinitionService.platformSetting(saveDTO.settingKey());
        if (setting.isPresent()) {
            WorkspaceContextGuard.assertPlatform();
            return saveExtension(setting.get(), saveDTO);
        }
        // 1. 按注册表解析设置组并转换成强类型值
        SettingDefinitionType type = requiredType(saveDTO.settingKey());
        Object value = parseSubmittedValue(type, saveDTO.value());

        // 2. IP 黑名单、IP 白名单逐条检查，提示出错的那一条；扫码平台加密新填写的密钥并检查开启的平台
        if (value instanceof IpBlockSetting ipBlockSetting) {
            assertIpBlockRules(ipBlockSetting);
        }
        if (value instanceof IpAllowSetting ipAllowSetting) {
            assertIpAllowRules(ipAllowSetting, true);
        }
        if (value instanceof LoginIdentitySetting loginIdentitySetting) {
            value = prepareOAuthLogins(loginIdentitySetting, saveDTO.value());
        }

        // 3. 写入平台默认设置，提交后让设置缓存失效由写入流程统一处理
        return writePlatform(type, value, saveDTO);
    }

    /**
     * 保存前先执行模块校验，再复用系统的版本检查、操作日志和事务后缓存清理
     *
     * @param setting 已注册的平台设置
     * @param saveDTO 保存请求（含记录 ID、版本号和定义版本号）
     * @param <T>     配置值类型
     * @return {@link Long} 设置值 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    private <T extends Record> Long saveExtension(PlatformSetting<T> setting, SysSettingValueSaveDTO saveDTO) {
        T value = JsonUtils.convertValue(saveDTO.value(), setting.type());
        if (value == null) {
            throw BizException.i18n("system.setting.value.format-invalid");
        }
        setting.validate().accept(value);
        if (!validator.validate(value).isEmpty()) {
            throw BizException.i18n("system.setting.value.content-invalid");
        }
        SysSettingDefinition definition = sysSettingDefinitionService.getEnabledByKey(setting.key());
        if (definition == null) {
            throw BizException.i18n("system.setting.definition.not-initialized");
        }
        if (saveDTO.definitionVersion() != null) {
            VersionChecks.assertMatches(definition.getVersion(), saveDTO.definitionVersion());
        }
        SysSettingValue existing = sysSettingValueRepository.findByScope(
            SettingScope.PLATFORM.getCode(), SysSettingValue.PLATFORM_SCOPE_ID, setting.key());
        VersionChecks.assertMatchedOrAbsent(existing, saveDTO.id(), saveDTO.version());
        return saveSettingValue(SettingScope.PLATFORM, SysSettingValue.PLATFORM_SCOPE_ID, setting.key(),
            JsonUtils.requireObjectNode(value), existing);
    }

    /**
     * 按插件登记的键和类型读取平台设置
     *
     * @param key  注册的设置键
     * @param type 对应的设置类型
     * @param <T>  配置值类型
     * @return {@link T} 合并默认值后的配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    public <T extends Record> T getPlatformSetting(String key, Class<T> type) {
        var setting = sysSettingDefinitionService.platformSetting(key)
            .filter(item -> item.type().equals(type))
            .orElseThrow(() -> BizException.i18n("system.setting.item.not-found"));
        return settingViewCache.getPlatformPolicy(key, () -> {
            var values = sysSettingValueRepository.findValuesByScopeAndKeys(
                SettingScope.PLATFORM.getCode(), SysSettingValue.PLATFORM_SCOPE_ID, Set.of(key));
            ObjectNode effective = JsonUtils.mergeObjectNodes(JsonUtils.toJson(setting.defaults()), values.get(key));
            return readValue(effective, type, key);
        });
    }

    /**
     * 整理提交的扫码平台配置：新填写的应用密钥加密保存，留空或提交掩码时沿用已保存的密文
     * 开启的平台须插件已启用、回调地址指向本平台的回调页，且配置完整到能创建客户端
     *
     * @param submitted       提交的登录身份策略
     * @param submittedFields 原始提交字段，用于区分未传字段与反序列化补出的默认值
     * @return {@link LoginIdentitySetting} 应用密钥均为密文的策略
     * @throws BizException 插件未启用、回调地址不符合要求、配置不完整或原密钥无法解密时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private LoginIdentitySetting prepareOAuthLogins(LoginIdentitySetting submitted, Map<String, Object> submittedFields) {
        LoginIdentitySetting stored = loadPlatformValue(SettingDefinitionType.LOGIN_IDENTITY_POLICY,
            LoginIdentitySetting.class);
        // 旧请求未传小程序配置时保留原值，显式提交时仍按既有规则处理密钥与启停状态
        OAuthLoginSetting miniProgram = stored.wechatLogin().miniProgram();
        if (submittedFields.get("wechatLogin") instanceof Map<?, ?> wechatFields
            && wechatFields.containsKey("miniProgram")) {
            miniProgram = prepareOAuthLogin(
                IdentityType.WECHAT, submitted.wechatLogin().miniProgram(),
                stored.wechatLogin().miniProgram(), LoginDevice.MINI_PROGRAM);
        }
        return submitted.withOAuthLogins(
                prepareOAuthLogin(IdentityType.WECOM, submitted.wecomLogin(), stored.wecomLogin(), LoginDevice.WEB),
                prepareOAuthLogin(IdentityType.FEISHU, submitted.feishuLogin(), stored.feishuLogin(), LoginDevice.WEB),
                prepareOAuthLogin(IdentityType.DINGTALK, submitted.dingtalkLogin(), stored.dingtalkLogin(), LoginDevice.WEB))
            .toBuilder()
            .wechatLogin(new WeChatLoginSetting(
                prepareOAuthLogin(IdentityType.WECHAT, submitted.wechatLogin().web(), stored.wechatLogin().web(), LoginDevice.WEB),
                prepareOAuthLogin(IdentityType.WECHAT, submitted.wechatLogin().mobileApp(), stored.wechatLogin().mobileApp(), LoginDevice.MOBILE_APP),
                miniProgram))
            .build();
    }

    /**
     * 整理一个扫码平台的配置
     *
     * @param identityType 扫码平台身份类型
     * @param submitted    提交的配置，应用密钥为明文、掩码或空
     * @param stored       已保存的配置，应用密钥为密文
     * @param loginDevice  登录端类型
     * @return {@link OAuthLoginSetting} 应用密钥为密文的配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private OAuthLoginSetting prepareOAuthLogin(IdentityType identityType, OAuthLoginSetting submitted,
                                                OAuthLoginSetting stored, LoginDevice loginDevice) {
        if (submitted == null) {
            return null;
        }

        // 1. 设置页不回显密钥，留空或原样提交掩码表示不修改
        String secret = submitted.appSecret();
        OAuthLoginSetting prepared = secret == null || Chars.MASK.equals(secret)
            ? submitted.withAppSecret(stored == null ? null : stored.appSecret())
            : submitted.withAppSecret(secretCipher.encrypt(secret));
        if (!prepared.enabled()) {
            return prepared;
        }

        // 2. 开启的平台检查回调地址，再交给插件确认配置完整；插件未启用时同样拒绝
        oauthLoginRegistry.requireDriver(identityType);
        if (loginDevice == LoginDevice.WEB && !prepared.redirectUriMatches(identityType.oauthProvider())) {
            throw BizException.i18n("system.oauth.redirect-uri.invalid",
                OAuthLoginSetting.CALLBACK_PATH + identityType.oauthProvider());
        }
        oauthLoginRegistry.open(identityType, prepared, loginDevice);
        return prepared;
    }

    /**
     * 检查 IP 黑名单规则：地址必须填写且是有效的 IP 或网段，同一网段不重复，也不能覆盖管理员当前的 IP
     * 通用校验只能提示设置不符合要求，这里先逐条检查，提示中带上出问题的地址
     *
     * @param setting 提交的 IP 黑名单
     * @throws BizException 规则地址为空、无效、重复或覆盖当前 IP 时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private void assertIpBlockRules(IpBlockSetting setting) {
        if (setting.rules() == null) {
            return;
        }

        // 1. 逐条检查格式，写法不同但范围相同的网段也算重复
        assertIpRuleAddresses(setting.rules(), "system.setting.ip-block.address-required",
            "system.setting.ip-block.address-invalid", "system.setting.ip-block.address-duplicate");

        // 2. 拉黑当前 IP 后管理员自己也无法重新登录
        String clientIp = IpUtils.getClientIp();
        IpBlockSetting.Rule selfRule = setting.findRule(clientIp);
        if (selfRule != null) {
            throw BizException.i18n("system.setting.ip-block.self-blocked", clientIp, selfRule.address().strip());
        }
    }

    /**
     * 检查 IP 白名单规则：地址必须填写且是有效的 IP 或网段，同一网段不重复；
     * 开启白名单时规则不能为空；启用当前操作人 IP 校验时，当前客户端 IP 必须命中规则，避免误配后限制当前管理员访问
     *
     * @param setting          提交的 IP 白名单
     * @param checkSelfLockout 是否校验当前操作管理员的客户端 IP 命中规则；平台后台代管保存租户设置时传 {@code false}
     * @throws BizException 规则地址为空、无效、重复，或开启时列表为空、启用当前 IP 校验却未命中规则时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private void assertIpAllowRules(IpAllowSetting setting, boolean checkSelfLockout) {
        // 1. 逐条检查格式，写法不同但范围相同的网段也算重复
        assertIpRuleAddresses(setting.rules(), "system.setting.ip-allow.address-required",
            "system.setting.ip-allow.address-invalid", "system.setting.ip-allow.address-duplicate");

        // 2. 开启白名单时必须保留至少一条规则；自助维护时须覆盖当前管理员真实客户端 IP
        if (!setting.enabled()) {
            return;
        }
        if (setting.rules().isEmpty()) {
            throw BizException.i18n("system.setting.ip-allow.rules-required");
        }
        if (!checkSelfLockout) {
            return;
        }
        String clientIp = IpUtils.getClientIp();
        if (StringUtils.isBlank(clientIp)) {
            throw BizException.i18n("system.setting.ip-allow.client-ip-unknown");
        }
        if (setting.findRule(clientIp) == null) {
            throw BizException.i18n("system.setting.ip-allow.self-not-allowed", clientIp);
        }
    }

    /**
     * 校验每条规则的地址，同一网段的不同写法也算重复，错误提示沿用对应设置组的文案
     *
     * @param rules        地址规则
     * @param requiredKey  地址为空时的文案键
     * @param invalidKey   地址格式错误时的文案键
     * @param duplicateKey 地址重复时的文案键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static void assertIpRuleAddresses(List<IpBlockSetting.Rule> rules,
                                              @PropertyKey(resourceBundle = "i18n.messages") String requiredKey,
                                              @PropertyKey(resourceBundle = "i18n.messages") String invalidKey,
                                              @PropertyKey(resourceBundle = "i18n.messages") String duplicateKey) {
        Set<String> ranges = new HashSet<>();
        for (IpBlockSetting.Rule rule : rules) {
            if (rule == null || StringUtils.isBlank(rule.address())) {
                throw BizException.i18n(requiredKey);
            }
            String range = IpUtils.normalizeRange(rule.address());
            if (range == null) {
                throw BizException.i18n(invalidKey, rule.address().strip());
            }
            if (!ranges.add(range)) {
                throw BizException.i18n(duplicateKey, rule.address().strip());
            }
        }
    }

    /**
     * 获取平台生效的登录身份策略，供登录页配置接口返回可用方式，登录流程判断是否允许记住登录
     *
     * @return {@link LoginIdentitySetting} 平台登录身份策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public LoginIdentitySetting getPlatformLoginIdentitySetting() {
        return getCachedPlatformValue(SettingDefinitionType.LOGIN_IDENTITY_POLICY, LoginIdentitySetting.class);
    }

    /**
     * 获取平台生效的验证码策略，供登录、绑定和验证身份时签发验证码
     *
     * @return {@link VerifyCodeSetting} 平台验证码策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    public VerifyCodeSetting getPlatformVerifyCodeSetting() {
        return getCachedPlatformValue(SettingDefinitionType.VERIFY_CODE_POLICY, VerifyCodeSetting.class);
    }

    /**
     * 获取平台生效的 IP 黑名单，供登录、发送登录验证码和图形验证前拦截名单内的 IP
     *
     * @return {@link IpBlockSetting} 平台 IP 黑名单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public IpBlockSetting getPlatformIpBlockSetting() {
        return getCachedPlatformValue(SettingDefinitionType.IP_BLOCK_POLICY, IpBlockSetting.class);
    }

    /**
     * 获取指定工作区生效的 IP 白名单：平台与各租户完全隔离，互不继承覆盖；
     * 命中工作区级短缓存，避免全请求白名单拦截器高频访问数据库
     *
     * @param tenantId 目标工作区租户 ID，平台后台为 {@code null}
     * @return {@link IpAllowSetting} 目标工作区生效的 IP 白名单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public IpAllowSetting getWorkspaceIpAllowSetting(Long tenantId) {
        return settingViewCache.getWorkspacePolicy(tenantId, IpAllowSetting.SETTING_KEY,
            () -> loadWorkspaceIpAllowSetting(tenantId));
    }

    /**
     * 加载指定工作区独立保存的 IP 白名单，并与代码默认值合并
     *
     * @param tenantId 目标工作区租户 ID，平台后台为 {@code null}
     * @return {@link IpAllowSetting} 工作区生效的 IP 白名单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private IpAllowSetting loadWorkspaceIpAllowSetting(Long tenantId) {
        SettingScope scope = tenantId == null ? SettingScope.PLATFORM : SettingScope.TENANT;
        Long scopeId = Objects.requireNonNullElse(tenantId, SysSettingValue.PLATFORM_SCOPE_ID);
        Map<String, String> values = sysSettingValueRepository.findValuesByScopeAndKeys(
            scope.getCode(), scopeId, Set.of(IpAllowSetting.SETTING_KEY));
        String stored = values.get(IpAllowSetting.SETTING_KEY);
        if (StringUtils.isBlank(stored)) {
            return IpAllowSetting.defaultSetting();
        }
        ObjectNode defaultNode = JsonUtils.requireObjectNode(IpAllowSetting.defaultSetting());
        ObjectNode effective = JsonUtils.mergeObjectNodes(JsonUtils.toJson(defaultNode), stored);
        return readValue(effective, IpAllowSetting.class, IpAllowSetting.SETTING_KEY);
    }

    /**
     * 获取平台生效的登录会话安全策略，供认证流程限制同一用户同一登录端的活跃会话数量
     *
     * @return {@link LoginSessionSetting} 平台登录会话安全策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public LoginSessionSetting getPlatformLoginSessionSetting() {
        return getCachedPlatformValue(SettingDefinitionType.LOGIN_SESSION_POLICY, LoginSessionSetting.class);
    }

    /**
     * {@inheritDoc}
     * 用户上下文缓存不区分登录端，取平台登录会话策略中最长的免登录时长
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    public Duration userContextCacheTtl() {
        return getPlatformLoginSessionSetting().maxRetentionTtl();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    public String settingVersion(Long tenantId) {
        return settingViewCache.currentVersion(tenantId);
    }

    /**
     * 获取平台生效的登录失败锁定策略，供登录流程累计失败次数和判断锁定
     *
     * @return {@link LoginLockSetting} 平台登录失败锁定策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public LoginLockSetting getPlatformLoginLockSetting() {
        return getCachedPlatformValue(SettingDefinitionType.LOGIN_LOCK_POLICY, LoginLockSetting.class);
    }

    /**
     * 获取平台生效的登录人机验证策略，供登录流程生成校验参数并检查浏览器的计算结果
     *
     * @return {@link LoginCaptchaSetting} 平台登录人机验证策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public LoginCaptchaSetting getPlatformLoginCaptchaSetting() {
        return getCachedPlatformValue(SettingDefinitionType.LOGIN_CAPTCHA_POLICY, LoginCaptchaSetting.class);
    }

    /**
     * 获取平台生效的代入安全策略，供代入流程签发代入令牌、计算超时收尾与提示条倒计时
     *
     * @return {@link ImpersonationSetting} 平台代入安全策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    public ImpersonationSetting getPlatformImpersonationSetting() {
        return getCachedPlatformValue(SettingDefinitionType.IMPERSONATION_POLICY, ImpersonationSetting.class);
    }

    /**
     * 平台当前的高级筛选上限，保存视图和编译查询都会读它
     *
     * @return {@link TableFilterSetting} 平台高级筛选策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    public TableFilterSetting getPlatformTableFilterSetting() {
        return getCachedPlatformValue(SettingDefinitionType.TABLE_FILTER_POLICY, TableFilterSetting.class);
    }

    /**
     * 读取租户生效的文件上传规则：平台值为基础，租户可见字段上有租户值时覆盖平台值
     * <p>
     * 平台值走本机缓存；租户值每次读取，保证平台代管或租户自助修改后立即生效
     *
     * @param tenantId 租户 ID，平台为 null
     * @return {@link FileUploadSetting} 生效的文件上传规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    public FileUploadSetting getFileUploadSetting(Long tenantId) {
        return getTenantEffectiveValue(SettingDefinitionType.FILE_UPLOAD_POLICY, FileUploadSetting.class, tenantId);
    }

    /**
     * 当前工作区的 Excel 任务上限
     *
     * @param tenantId 工作区租户
     * @return {@link ExcelSetting} 工作区生效的导入导出限制
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public ExcelSetting getExcelSetting(Long tenantId) {
        return getTenantEffectiveValue(SettingDefinitionType.EXCEL_POLICY, ExcelSetting.class, tenantId);
    }

    /**
     * 读取租户生效的消息与邮件设置：平台值为基础，租户可见字段上有租户值时覆盖平台值
     *
     * @param tenantId 租户 ID，平台为 null
     * @return {@link MessageSetting} 生效的消息与邮件设置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    public MessageSetting getMessageSetting(Long tenantId) {
        return getTenantEffectiveValue(SettingDefinitionType.MESSAGE_POLICY, MessageSetting.class, tenantId);
    }

    /**
     * 读取工作区生效的用户偏好默认值：平台值为基础，租户可见字段上有租户值时覆盖平台值
     *
     * @param tenantId 租户 ID，平台为 null
     * @return {@link UserPreferenceSetting} 生效的偏好默认值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    public UserPreferenceSetting getUserPreferenceSetting(Long tenantId) {
        return getTenantEffectiveValue(SettingDefinitionType.USER_PREFERENCE, UserPreferenceSetting.class, tenantId);
    }

    /**
     * 读取平台密码策略；账号凭据全局共用，所有工作区都按这一份策略判定
     *
     * @return {@link PasswordSetting} 平台密码策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public PasswordSetting getPlatformPasswordSetting() {
        return getCachedPlatformValue(SettingDefinitionType.PASSWORD_POLICY, PasswordSetting.class);
    }

    /**
     * 获取平台生效的系统监控告警策略，供阈值巡检与实例失联告警引擎读取
     *
     * @return {@link MonitorAlertSetting} 平台监控告警策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public MonitorAlertSetting getPlatformMonitorAlertSetting() {
        return getCachedPlatformValue(SettingDefinitionType.MONITOR_ALERT_POLICY, MonitorAlertSetting.class);
    }

    /**
     * 读取工作区生效的回收站策略：平台值为基础，租户可见字段上有租户值时覆盖平台值
     *
     * @param tenantId 租户 ID，平台为 null
     * @return {@link RecycleBinSetting} 生效的回收站策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public RecycleBinSetting getRecycleBinSetting(Long tenantId) {
        return getTenantEffectiveValue(SettingDefinitionType.RECYCLE_BIN_POLICY, RecycleBinSetting.class, tenantId);
    }

    /**
     * 以平台值为基础合并租户值：只采用租户可见字段上的非空租户值；平台值走本机缓存，租户值每次读取
     *
     * @param type      设置组
     * @param valueType 设置值类型
     * @param tenantId  租户 ID，平台为 null
     * @param <T>       设置值类型
     * @return {@code T} 生效值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private <T> T getTenantEffectiveValue(SettingDefinitionType type, Class<T> valueType, Long tenantId) {
        // 1. 平台值作为合并基础，平台工作区直接返回
        T platform = getCachedPlatformValue(type, valueType);
        if (tenantId == null) {
            return platform;
        }

        // 2. 读取该租户保存的字段，没有保存时沿用平台值
        ObjectNode tenant = JsonUtils.toObjectNode(sysSettingValueRepository.findValuesByScopeAndKeys(
            SettingScope.TENANT.getCode(), tenantId, Set.of(type.getSettingKey())).get(type.getSettingKey()));
        if (ObjectUtils.isEmpty(tenant)) {
            return platform;
        }

        // 3. 只应用租户可见且未锁定的字段，最后按完整设置类型校验
        ObjectNode effective = JsonUtils.convertValue(platform, ObjectNode.class);
        Map<String, SettingFieldAccess> access = sysSettingDefinitionService.getFieldAccess(type);
        for (SettingFieldDefinition field : type.getFields()) {
            JsonNode tenantField = tenant.get(field.fieldKey());
            if (!field.accessLocked() && access.get(field.fieldKey()).isTenantVisible() && ObjectUtils.isNotEmpty(tenantField)) {
                effective.set(field.fieldKey(), tenantField);
            }
        }
        return readValue(effective, valueType, type.getSettingKey());
    }

    /**
     * 从安全策略缓存取平台生效值；未命中或有人改过设置时，重新合并代码默认值和平台保存值
     *
     * @param type      设置注册项
     * @param valueType 目标类型
     * @param <T>       目标类型
     * @return {@code T} 平台生效值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private <T> T getCachedPlatformValue(SettingDefinitionType type, Class<T> valueType) {
        return settingViewCache.getPlatformPolicy(type.getSettingKey(), () -> loadPlatformValue(type, valueType));
    }

    /**
     * 合并代码默认值和平台保存值，转成强类型设置
     *
     * @param type      设置注册项
     * @param valueType 目标类型
     * @param <T>       目标类型
     * @return {@code T} 平台生效值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private <T> T loadPlatformValue(SettingDefinitionType type, Class<T> valueType) {
        Map<String, String> platformValues = sysSettingValueRepository.findValuesByScopeAndKeys(
            SettingScope.PLATFORM.getCode(), SysSettingValue.PLATFORM_SCOPE_ID, Set.of(type.getSettingKey()));
        ObjectNode effective = JsonUtils.mergeObjectNodes(defaultJson(type), platformValues.get(type.getSettingKey()));
        return readValue(effective, valueType, type.getSettingKey());
    }

    /**
     * 平台管理员保存指定租户的设置组
     *
     * @param tenantId 租户 ID
     * @param saveDTO  设置组保存请求
     * @return {@link Long} 设置值 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public Long saveTenant(Long tenantId, SysSettingValueSaveDTO saveDTO) {
        return writeTenant(tenantId, saveDTO, false);
    }

    /**
     * 租户管理员保存当前租户的设置组
     *
     * @param tenantId 当前租户 ID
     * @param saveDTO  设置组保存请求
     * @return {@link Long} 设置值 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public Long saveTenantSelf(Long tenantId, SysSettingValueSaveDTO saveDTO) {
        return writeTenant(tenantId, saveDTO, true);
    }

    /**
     * 解析提交值，并按字段权限保存租户设置
     *
     * @param tenantId   租户 ID
     * @param saveDTO    设置组保存请求
     * @param tenantSelf true 表示租户管理员自助保存
     * @return {@link Long} 设置值 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private Long writeTenant(Long tenantId, SysSettingValueSaveDTO saveDTO, boolean tenantSelf) {
        SettingDefinitionType type = requiredType(saveDTO.settingKey());
        Object value = parseSubmittedValue(type, saveDTO.value());
        return writeTenant(tenantId, type, value, saveDTO, tenantSelf);
    }

    /**
     * 平台管理员删除指定租户的整个设置组值
     *
     * @param tenantId   租户 ID
     * @param settingKey 设置组 key
     * @param id         预期设置值记录 ID
     * @param version    预期设置值乐观锁版本
     * @return {@code boolean} 是否删除成功
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public boolean removeTenantValue(Long tenantId, String settingKey, Long id, Integer version) {
        // 恢复指定租户的继承状态仅限平台身份操作
        WorkspaceContextGuard.assertPlatform();
        requireTenantId(tenantId);
        SettingDefinitionType type = requiredType(settingKey);
        SysSettingValue existing = sysSettingValueRepository.findByScope(
            SettingScope.TENANT.getCode(), tenantId, type.getSettingKey());
        VersionChecks.assertMatchedIdAndVersion(existing, id, version);
        VersionChecks.assertUpdated(sysSettingValueRepository.removeByIdAndVersion(existing.getId(), existing.getVersion()));
        operationLog.update(tenantId, settingKey)
            .record("system.operation.setting.inherit");
        evictSettingCachesAfterCommit(SettingScope.TENANT, tenantId);
        return true;
    }

    /**
     * 租户管理员恢复设置组中可编辑字段的继承状态，只读字段仍保留平台管理员为该租户保存的值
     *
     * @param tenantId   当前租户 ID
     * @param settingKey 设置组 key
     * @param id         预期设置值记录 ID
     * @param version    预期设置值乐观锁版本
     * @return {@code boolean} 是否发生变化
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public boolean removeTenantSelfValue(Long tenantId, String settingKey, Long id, Integer version) {
        requireTenantId(tenantId);
        SettingDefinitionType type = requiredType(settingKey);

        // 1. 核对记录 ID 和版本，防止恢复期间被覆盖或重建
        SysSettingValue existing = sysSettingValueRepository.findByScope(
            SettingScope.TENANT.getCode(), tenantId, type.getSettingKey());
        VersionChecks.assertMatchedIdAndVersion(existing, id, version);

        // 2. 移除租户可编辑字段，使其恢复继承平台值；平台维护的只读字段保持不变
        String previous = existing.getSettingValue();
        ObjectNode stored = requiredObject(previous, type.getSettingKey());
        Map<String, SettingFieldAccess> access = sysSettingDefinitionService.getFieldAccess(type);
        type.getFields().stream()
            .filter(field -> access.get(field.fieldKey()).isTenantEditable())
            .forEach(field -> stored.remove(field.fieldKey()));

        // 3. 有剩余字段则按原版本更新记录，否则按原 ID 与版本删除记录；提交后清除该租户的设置缓存
        if (stored.equals(JsonUtils.fromJson(previous, JsonNode.class))) {
            return false;
        }
        persistFilteredTenantValue(existing, stored);
        operationLog.update(existing.getId(), settingKey)
            .record("system.operation.setting.inherit");
        evictSettingCachesAfterCommit(SettingScope.TENANT, tenantId);
        return true;
    }

    /**
     * 字段访问策略收紧后，从全部租户设置值中批量清除指定字段
     *
     * @param type      设置注册项
     * @param fieldKeys 要清除的字段 key
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @BizTransactional
    public void removeTenantFields(SettingDefinitionType type, Collection<String> fieldKeys) {
        if (ObjectUtils.isEmpty(fieldKeys)) {
            return;
        }

        // 1. 逐条移除指定字段，仅处理实际发生变化的记录
        List<SysSettingValue> changedValues = new ArrayList<>();
        List<SysSettingValue> emptyValues = new ArrayList<>();
        for (SysSettingValue value : sysSettingValueRepository.findTenantValuesByKey(type.getSettingKey())) {
            ObjectNode stored = requiredObject(value.getSettingValue(), type.getSettingKey());
            boolean removedAny = false;
            for (String fieldKey : fieldKeys) {
                removedAny |= stored.remove(fieldKey) != null;
            }
            if (!removedAny) {
                continue;
            }
            if (stored.isEmpty()) {
                emptyValues.add(value);
            } else {
                value.setSettingValue(JsonUtils.toJson(stored));
                changedValues.add(value);
            }
        }

        // 2. 批量更新或按原 ID 与版本删除受影响的记录并校验结果；提交后清除全部设置缓存
        if (!changedValues.isEmpty()) {
            VersionChecks.assertUpdated(sysSettingValueRepository.updateAll(changedValues));
        }
        for (SysSettingValue emptyValue : emptyValues) {
            VersionChecks.assertUpdated(
                sysSettingValueRepository.removeByIdAndVersion(emptyValue.getId(), emptyValue.getVersion()));
        }
        if (changedValues.isEmpty() && emptyValues.isEmpty()) {
            return;
        }

        settingViewCache.evictAllAfterCommit();
    }

    /**
     * 获取租户视图，逐字段应用租户可见性、编辑权限和取值来源
     *
     * @param tenantId        租户 ID
     * @param tenantSelf      true 表示租户管理员自助视图
     * @param includeEditMeta true 表示附带真实数据库快照的 editMeta（不入缓存）
     * @return {@link SysSettingViewVO} 租户强类型设置结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private SysSettingViewVO getTenantSettings(Long tenantId, boolean tenantSelf, boolean includeEditMeta) {
        // 1. 平台代管要求平台身份；租户自助入口已限定为当前租户，此处不要求平台身份
        if (!tenantSelf) {
            WorkspaceContextGuard.assertPlatform();
        }

        // 2. 分别批量读取当前已装配模块可用的平台值、租户值和启用定义
        List<SettingDefinitionType> availableTypes = SettingDefinitionType.availableTypes(capabilityRegistry::hasModule);
        Set<String> settingKeys = availableTypes.stream()
            .map(SettingDefinitionType::getSettingKey)
            .collect(Collectors.toUnmodifiableSet());
        Map<String, SysSettingValue> platformRows = sysSettingValueRepository.findByScopeAndKeys(
            SettingScope.PLATFORM.getCode(), SysSettingValue.PLATFORM_SCOPE_ID, settingKeys);
        Map<String, SysSettingValue> tenantRows = sysSettingValueRepository.findByScopeAndKeys(
            SettingScope.TENANT.getCode(), tenantId, settingKeys);
        Map<SettingDefinitionType, SysSettingDefinition> definitions = sysSettingDefinitionService.getRequiredRegistered();

        // 3. 计算租户视角下各设置组的生效值和字段状态
        Map<SettingDefinitionType, ObjectNode> effectiveValues = new EnumMap<>(SettingDefinitionType.class);
        List<SysSettingViewVO.Field> fields = new ArrayList<>();
        Map<String, SysSettingViewVO.SettingEditMetaVO> editMeta = includeEditMeta ? new LinkedHashMap<>() : null;
        for (SettingDefinitionType type : availableTypes) {
            SysSettingDefinition definition = definitions.get(type);
            SysSettingValue platformRow = platformRows.get(type.getSettingKey());
            SysSettingValue tenantRow = tenantRows.get(type.getSettingKey());
            // IP 白名单平台与租户各自独立，租户视图从代码默认值开始，不继承也看不到平台白名单
            ObjectNode effective = type == SettingDefinitionType.IP_ALLOW_POLICY
                ? requiredObject(definition.getDefaultValue(), type.getSettingKey())
                : JsonUtils.mergeObjectNodes(definition.getDefaultValue(),
                platformRow == null ? null : platformRow.getSettingValue());
            ObjectNode tenant = JsonUtils.toObjectNode(tenantRow == null ? null : tenantRow.getSettingValue());

            appendFieldStates(type, effective, tenant, sysSettingDefinitionService.getFieldAccess(type, definition), fields,
                SettingFieldAccess::isTenantVisible,
                tenantSelf ? SettingFieldAccess::isTenantEditable : SettingFieldAccess::isTenantVisible);
            effectiveValues.put(type, effective);
            if (editMeta != null) {
                boolean independent = type == SettingDefinitionType.IP_ALLOW_POLICY;
                editMeta.put(type.getSettingKey(), new SysSettingViewVO.SettingEditMetaVO(
                    tenantRow == null ? null : tenantRow.getId(),
                    tenantRow == null ? null : tenantRow.getVersion(),
                    definition.getVersion(),
                    independent || platformRow == null ? null : platformRow.getId(),
                    independent || platformRow == null ? null : platformRow.getVersion()));
            }
        }

        // 4. 组装各设置组的生效值和字段权限
        return buildView(effectiveValues, fields, Map.of(), editMeta);
    }

    /**
     * 保存完整平台设置组
     *
     * @param type    设置注册项
     * @param value   强类型设置值
     * @param saveDTO 保存请求（含记录 ID、版本号和定义版本号）
     * @return {@link Long} 设置值 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private Long writePlatform(SettingDefinitionType type, Object value, SysSettingValueSaveDTO saveDTO) {
        // 1. 平台全局默认仅限平台身份写入
        WorkspaceContextGuard.assertPlatform();

        // 2. 校验提交值、设置组注册状态以及定义与记录版本号
        validateValue(type, value);
        SysSettingDefinition definition = sysSettingDefinitionService.getRequired(type);
        if (saveDTO.definitionVersion() != null) {
            VersionChecks.assertMatches(definition.getVersion(), saveDTO.definitionVersion());
        }
        SysSettingValue existing = sysSettingValueRepository.findByScope(
            SettingScope.PLATFORM.getCode(), SysSettingValue.PLATFORM_SCOPE_ID, type.getSettingKey());
        VersionChecks.assertMatchedOrAbsent(existing, saveDTO.id(), saveDTO.version());

        // 3. 保存平台默认值，供各租户继承；提交后清除全部设置缓存
        return saveSettingValue(SettingScope.PLATFORM, SysSettingValue.PLATFORM_SCOPE_ID, type.getSettingKey(),
            JsonUtils.requireObjectNode(value), existing);
    }

    /**
     * 按平台管理员或租户管理员的字段权限保存租户设置组
     *
     * @param tenantId   租户 ID
     * @param type       设置注册项
     * @param value      强类型设置值
     * @param saveDTO    保存请求（含记录 ID、版本号、定义版本及继承的平台记录版本）
     * @param tenantSelf true 表示租户管理员自助保存
     * @return {@link Long} 设置值 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private Long writeTenant(Long tenantId, SettingDefinitionType type, Object value,
                             SysSettingValueSaveDTO saveDTO, boolean tenantSelf) {
        // 1. 平台代管要求平台身份；租户自助入口已限定为当前租户，此处继续校验租户和设置值
        if (!tenantSelf) {
            WorkspaceContextGuard.assertPlatform();
        }
        requireTenantId(tenantId);
        validateValue(type, value);

        // 2. 核对定义版本、继承源（独立 IP 白名单除外）和当前租户覆盖行 ID/版本
        SysSettingDefinition definition = sysSettingDefinitionService.getRequired(type);
        VersionChecks.assertMatches(definition.getVersion(), saveDTO.definitionVersion());
        if (type != SettingDefinitionType.IP_ALLOW_POLICY) {
            SysSettingValue platformRow = sysSettingValueRepository.findByScope(
                SettingScope.PLATFORM.getCode(), SysSettingValue.PLATFORM_SCOPE_ID, type.getSettingKey());
            VersionChecks.assertMatchedOrAbsent(platformRow, saveDTO.inheritedId(), saveDTO.inheritedVersion());
        }
        Map<String, SettingFieldAccess> access = sysSettingDefinitionService.getFieldAccess(type, definition);
        SysSettingValue existing = sysSettingValueRepository.findByScope(
            SettingScope.TENANT.getCode(), tenantId, type.getSettingKey());
        VersionChecks.assertMatchedOrAbsent(existing, saveDTO.id(), saveDTO.version());

        // 3. 在租户现有值上合并，保留平台维护的只读字段
        ObjectNode submitted = JsonUtils.requireObjectNode(value);
        ObjectNode filtered = ObjectUtils.isEmpty(existing)
            ? JsonUtils.newObjectNode()
            : requiredObject(existing.getSettingValue(), type.getSettingKey());

        // 4. 按字段权限过滤提交值，平台专属字段从租户记录里移除，租户自助保存时，只能改自己能编辑的字段
        for (var field : type.getFields()) {
            SettingFieldAccess fieldAccess = access.get(field.fieldKey());
            if (fieldAccess == SettingFieldAccess.PLATFORM_ONLY) {
                filtered.remove(field.fieldKey());
            } else if (!tenantSelf || fieldAccess.isTenantEditable()) {
                filtered.set(field.fieldKey(), submitted.get(field.fieldKey()));
            }
        }

        // 5. 引用文件的字段只能指向本租户可用的文件；IP 白名单按合并后的租户生效值校验格式与去重，租户自助保存时还须校验当前客户端 IP
        if (type == SettingDefinitionType.MESSAGE_POLICY) {
            assertTenantEmailLogo(tenantId, filtered.get(MESSAGE_EMAIL_LOGO_FIELD));
        }
        if (type == SettingDefinitionType.IP_ALLOW_POLICY) {
            ObjectNode effectiveAllow = JsonUtils.mergeObjectNodes(
                JsonUtils.toJson(IpAllowSetting.defaultSetting()), JsonUtils.toJson(filtered));
            assertIpAllowRules(readValue(effectiveAllow, IpAllowSetting.class, IpAllowSetting.SETTING_KEY), tenantSelf);
        }

        // 6. 保存合并后的设置值，提交成功后再清这个租户的设置缓存
        return saveSettingValue(SettingScope.TENANT, tenantId, type.getSettingKey(), filtered, existing);
    }

    /**
     * 校验租户邮件 Logo：为空或与平台当前 Logo 相同（沿用平台）时放行，否则必须是本租户未删除的图片文件
     * 文件服务依赖本服务读取上传设置，这里只读文件仓储，避免服务循环依赖
     *
     * @param tenantId  租户 ID
     * @param logoValue 合并后的 Logo 文件 ID 字段值
     * @throws BizException Logo 不是本租户的图片文件时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private void assertTenantEmailLogo(Long tenantId, JsonNode logoValue) {
        if (logoValue == null || logoValue.isNull()) {
            return;
        }
        Long fileId = logoValue.asLong();
        if (Objects.equals(fileId, getMessageSetting(null).emailLogoFileId())) {
            return;
        }
        SysFile file = UserContextHolder.callInWorkspace(tenantId, () -> sysFileRepository.findById(fileId));
        boolean usable = file != null && !FlagUtils.isTrue(file.getDeleted())
            && Objects.equals(file.getTenantId(), tenantId) && MessageSetting.isEmailLogoType(file.getMimeType());
        if (!usable) {
            log.warn("租户邮件 Logo 不是本租户的图片文件，保存已拒绝: tenantId={}, fileId={}", tenantId, fileId);
            throw BizException.i18n("message.setting.logo-invalid");
        }
    }

    /**
     * 保存指定归属的设置 JSON，已有则更新，否则新建
     * 直接使用调用方提供的 existing，空值表示已确认不存在
     *
     * @param scope      取值归属
     * @param scopeId    归属 ID
     * @param settingKey 设置键
     * @param value      已过滤 JSON 对象
     * @param existing   调用方已经查过的记录，空表示尚未保存过
     * @return {@link Long} 设置值 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private Long saveSettingValue(SettingScope scope, Long scopeId, String settingKey, ObjectNode value, SysSettingValue existing) {
        // 1. 序列化新设置，保留修改前的原文，用于判断是否记录操作日志
        String previous = existing == null ? null : existing.getSettingValue();
        String serialized = JsonUtils.toJson(value);
        ObjectNode normalized = requiredObject(serialized, settingKey);

        // 2. 已有设置按版本更新，成功后登记缓存清理和实际变更的操作日志
        if (ObjectUtils.isNotEmpty(existing)) {
            existing.setSettingValue(serialized);
            VersionChecks.assertUpdated(sysSettingValueRepository.update(existing));
            evictSettingCachesAfterCommit(scope, scopeId);
            // 新值由对象转换得到，较小的数字是 LongNode，而从原文解析出的是 IntNode，两边都从文本解析后再比较
            if (!Objects.equals(normalized, JsonUtils.fromJson(previous, JsonNode.class))) {
                operationLog.update(existing.getId(), settingKey)
                    .record("system.operation.setting.save");
            }
            return existing.getId();
        }

        // 3. 首次保存时新建设置，唯一索引冲突按并发修改处理
        SysSettingValue created = scope == SettingScope.PLATFORM
            ? SysSettingValue.ofPlatform(settingKey, serialized)
            : SysSettingValue.ofTenant(scopeId, settingKey, serialized);
        try {
            sysSettingValueRepository.save(created);
        } catch (DuplicateKeyException ex) {
            // 并发创建相同设置时由唯一索引拒绝，重试后进入更新分支
            throw BizException.of(ResultCode.CONCURRENT_UPDATE);
        }
        evictSettingCachesAfterCommit(scope, scopeId);
        operationLog.update(created.getId(), settingKey)
            .record("system.operation.setting.save");
        return created.getId();
    }

    /**
     * 提交后清除设置视图缓存；设置版本随之递增，用户上下文缓存按版本核对后自行失效，
     * 偏好时区变化不必另外清理用户上下文
     *
     * @param scope   取值归属
     * @param scopeId 归属 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private void evictSettingCachesAfterCommit(SettingScope scope, Long scopeId) {
        if (scope == SettingScope.PLATFORM) {
            settingViewCache.evictAllAfterCommit();
        } else {
            settingViewCache.evictTenantAfterCommit(scopeId);
        }
    }

    /**
     * 按当前视角的可见与可编辑规则生成字段状态，覆盖值为空时不改生效 JSON
     * 覆盖值仅在字段可见且已存值时替换对应字段，来源记为租户，否则维持平台
     *
     * @param type      设置组
     * @param effective 已合并定义默认值和平台值的生效 JSON，方法内可能按覆盖值改写
     * @param overlay   租户覆盖 JSON，平台视图传 {@code null}
     * @param access    字段访问配置
     * @param fields    累积的字段状态
     * @param visible   字段是否对当前视角可见
     * @param editable  字段是否对当前视角可编辑
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private void appendFieldStates(SettingDefinitionType type, ObjectNode effective, ObjectNode overlay,
                                   Map<String, SettingFieldAccess> access, List<SysSettingViewVO.Field> fields,
                                   Predicate<SettingFieldAccess> visible, Predicate<SettingFieldAccess> editable) {
        boolean overlayPresent = ObjectUtils.isNotEmpty(overlay);

        // 只有当前可见、未锁定且已保存租户值的字段才覆盖平台值
        for (SettingFieldDefinition field : type.getFields()) {
            SettingFieldAccess fieldAccess = access.get(field.fieldKey());
            boolean shown = visible.test(fieldAccess);
            JsonNode overlayField = overlayPresent ? overlay.get(field.fieldKey()) : null;
            boolean overridden = shown && !field.accessLocked() && ObjectUtils.isNotEmpty(overlayField);
            if (overridden) {
                effective.set(field.fieldKey(), overlayField);
            }

            SettingScope source = overridden ? SettingScope.TENANT : SettingScope.PLATFORM;
            fields.add(SysSettingViewVO.Field.builder()
                .settingKey(type.getSettingKey())
                .fieldKey(field.fieldKey())
                .access(fieldAccess)
                .visible(shown)
                .editable(editable.test(fieldAccess))
                .source(source.getCode())
                .build());
        }
    }

    /**
     * 将各组解析结果合并为设置中心返回对象
     *
     * @param values     设置组生效值
     * @param fields     字段状态
     * @param extensions 当前工作区可见的插件设置
     * @param editMeta   管理端编辑快照元数据，运行时缓存视图传 {@code null}
     * @return {@link SysSettingViewVO} 各设置组的生效值及字段权限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private SysSettingViewVO buildView(Map<SettingDefinitionType, ObjectNode> values, List<SysSettingViewVO.Field> fields,
                                       Map<String, ObjectNode> extensions,
                                       Map<String, SysSettingViewVO.SettingEditMetaVO> editMeta) {
        // 1. 解析并校验各组生效值
        SystemAppearanceSetting appearance = readValue(values.get(SettingDefinitionType.SYSTEM_APPEARANCE), SystemAppearanceSetting.class, SettingDefinitionType.SYSTEM_APPEARANCE.getSettingKey());
        UserPreferenceSetting userPreference = readValue(values.get(SettingDefinitionType.USER_PREFERENCE), UserPreferenceSetting.class, SettingDefinitionType.USER_PREFERENCE.getSettingKey());
        WatermarkSetting watermark = readValue(values.get(SettingDefinitionType.WATERMARK), WatermarkSetting.class, SettingDefinitionType.WATERMARK.getSettingKey());
        PasswordSetting passwordPolicy = readValue(values.get(SettingDefinitionType.PASSWORD_POLICY), PasswordSetting.class, SettingDefinitionType.PASSWORD_POLICY.getSettingKey());
        LoginIdentitySetting loginIdentityPolicy = readValue(values.get(SettingDefinitionType.LOGIN_IDENTITY_POLICY), LoginIdentitySetting.class, SettingDefinitionType.LOGIN_IDENTITY_POLICY.getSettingKey());
        LoginSessionSetting loginSessionPolicy = readValue(values.get(SettingDefinitionType.LOGIN_SESSION_POLICY), LoginSessionSetting.class, SettingDefinitionType.LOGIN_SESSION_POLICY.getSettingKey());
        LoginLockSetting loginLockPolicy = readValue(values.get(SettingDefinitionType.LOGIN_LOCK_POLICY), LoginLockSetting.class, SettingDefinitionType.LOGIN_LOCK_POLICY.getSettingKey());
        LoginCaptchaSetting loginCaptchaPolicy = readValue(values.get(SettingDefinitionType.LOGIN_CAPTCHA_POLICY), LoginCaptchaSetting.class, SettingDefinitionType.LOGIN_CAPTCHA_POLICY.getSettingKey());
        VerifyCodeSetting verifyCodePolicy = readValue(values.get(SettingDefinitionType.VERIFY_CODE_POLICY), VerifyCodeSetting.class, SettingDefinitionType.VERIFY_CODE_POLICY.getSettingKey());
        IpBlockSetting ipBlockPolicy = readValue(values.get(SettingDefinitionType.IP_BLOCK_POLICY), IpBlockSetting.class, SettingDefinitionType.IP_BLOCK_POLICY.getSettingKey());
        ImpersonationSetting impersonationPolicy = readValue(values.get(SettingDefinitionType.IMPERSONATION_POLICY), ImpersonationSetting.class, SettingDefinitionType.IMPERSONATION_POLICY.getSettingKey());
        TableFilterSetting tableFilterPolicy = readValue(values.get(SettingDefinitionType.TABLE_FILTER_POLICY), TableFilterSetting.class, SettingDefinitionType.TABLE_FILTER_POLICY.getSettingKey());
        FileUploadSetting fileUploadPolicy = readValue(values.get(SettingDefinitionType.FILE_UPLOAD_POLICY), FileUploadSetting.class, SettingDefinitionType.FILE_UPLOAD_POLICY.getSettingKey());
        MessageSetting messagePolicy = readValue(values.get(SettingDefinitionType.MESSAGE_POLICY), MessageSetting.class, SettingDefinitionType.MESSAGE_POLICY.getSettingKey());
        IpAllowSetting ipAllowPolicy = readValue(values.get(SettingDefinitionType.IP_ALLOW_POLICY), IpAllowSetting.class, SettingDefinitionType.IP_ALLOW_POLICY.getSettingKey());
        MonitorAlertSetting monitorAlertPolicy = readValue(values.get(SettingDefinitionType.MONITOR_ALERT_POLICY),
            MonitorAlertSetting.class, SettingDefinitionType.MONITOR_ALERT_POLICY.getSettingKey());
        RecycleBinSetting recycleBinPolicy = readValue(values.get(SettingDefinitionType.RECYCLE_BIN_POLICY),
            RecycleBinSetting.class, SettingDefinitionType.RECYCLE_BIN_POLICY.getSettingKey());

        // 2. 转换各设置组并组装字段状态
        return SysSettingViewVO.builder()
            .systemAppearance(sysSettingAssembler.toVO(appearance))
            .userPreference(sysSettingAssembler.toVO(userPreference))
            .watermark(sysSettingAssembler.toVO(watermark))
            .passwordPolicy(sysSettingAssembler.toVO(passwordPolicy))
            .loginIdentityPolicy(sysSettingAssembler.toVO(loginIdentityPolicy))
            .loginSessionPolicy(sysSettingAssembler.toVO(loginSessionPolicy))
            .loginLockPolicy(sysSettingAssembler.toVO(loginLockPolicy))
            .loginCaptchaPolicy(sysSettingAssembler.toVO(loginCaptchaPolicy))
            .verifyCodePolicy(sysSettingAssembler.toVO(verifyCodePolicy))
            .ipBlockPolicy(sysSettingAssembler.toVO(ipBlockPolicy))
            .impersonationPolicy(sysSettingAssembler.toVO(impersonationPolicy))
            .tableFilterPolicy(sysSettingAssembler.toVO(tableFilterPolicy))
            .excelPolicy(sysSettingAssembler.toVO(readValue(
                values.get(SettingDefinitionType.EXCEL_POLICY), ExcelSetting.class,
                SettingDefinitionType.EXCEL_POLICY.getSettingKey())))
            .fileUploadPolicy(sysSettingAssembler.toVO(fileUploadPolicy))
            .messagePolicy(sysSettingAssembler.toVO(messagePolicy))
            .monitorAlertPolicy(sysSettingAssembler.toVO(monitorAlertPolicy))
            .recycleBinPolicy(sysSettingAssembler.toVO(recycleBinPolicy))
            .extensions(extensions)
            .fields(List.copyOf(fields))
            .ipAllowPolicy(sysSettingAssembler.toVO(ipAllowPolicy))
            .editMeta(editMeta == null ? null : Collections.unmodifiableMap(editMeta))
            .build();
    }

    /**
     * 将 JSON 对象转换为强类型值并校验
     *
     * @param value      JSON 对象
     * @param valueType  目标类型
     * @param settingKey 设置组 key
     * @param <T>        目标类型
     * @return {@code T} 强类型值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private <T> T readValue(ObjectNode value, Class<T> valueType, String settingKey) {
        T parsed = JsonUtils.convertValue(value, valueType);
        if (ObjectUtils.isEmpty(parsed) || !validator.validate(parsed).isEmpty()) {
            // 合并结果不合法时记录设置组标识，用户侧返回通用提示
            log.warn("设置生效值格式错误: settingKey={}", settingKey);
            throw BizException.i18n("system.setting.value.read-failed");
        }
        return parsed;
    }

    /**
     * 校验提交值类型与 Bean Validation 约束
     *
     * @param type  设置注册项
     * @param value 强类型设置值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private void validateValue(SettingDefinitionType type, Object value) {
        if (!type.getValueType().isInstance(value)) {
            throw BizException.i18n("system.setting.value.format-invalid");
        }
        Set<ConstraintViolation<Object>> violations = validator.validate(value);
        if (!violations.isEmpty()) {
            String detail = violations.stream()
                .map(violation -> "%s %s".formatted(violation.getPropertyPath(), violation.getMessage()))
                .collect(Collectors.joining(Chars.SEMICOLON_SPACE));
            log.warn("系统设置提交校验未通过: settingKey={}, detail={}", type.getSettingKey(), detail);
            throw BizException.i18n("system.setting.value.content-invalid");
        }
    }

    /**
     * 把提交的 JSON 对象转成该设置组的强类型值；格式不对时拒绝写入
     *
     * @param type  设置注册项
     * @param value 提交的字段对象
     * @return {@link Object} 强类型设置值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @SuppressWarnings("unchecked")
    private Object parseSubmittedValue(SettingDefinitionType type, Map<String, Object> value) {
        Class<Object> valueType = (Class<Object>) type.getValueType();
        Object parsed = JsonUtils.convertValue(value, valueType);
        if (ObjectUtils.isEmpty(parsed)) {
            log.warn("系统设置提交值无法解析: settingKey={}", type.getSettingKey());
            throw BizException.i18n("system.setting.value.format-invalid");
        }
        return parsed;
    }

    /**
     * 解析必需 JSON 对象
     *
     * @param json       JSON 字符串
     * @param settingKey 设置组 key
     * @return {@link ObjectNode} JSON 对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private ObjectNode requiredObject(String json, String settingKey) {
        ObjectNode objectNode = JsonUtils.toObjectNode(json);
        if (ObjectUtils.isEmpty(objectNode)) {
            throw new IllegalStateException("设置值格式不正确, settingKey=%s".formatted(settingKey));
        }
        return objectNode;
    }

    /**
     * 获取注册设置组的默认 JSON
     *
     * @param type 设置注册项
     * @return {@link String} 默认 JSON
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private String defaultJson(SettingDefinitionType type) {
        return sysSettingDefinitionService.getRequired(type).getDefaultValue();
    }

    /**
     * 校验租户 ID
     *
     * @param tenantId 租户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private void requireTenantId(Long tenantId) {
        if (ObjectUtils.isEmpty(tenantId) || tenantId <= 0) {
            throw BizException.i18n("system.setting.value.tenant.required");
        }
    }

    /**
     * 按 key 获取注册设置组
     *
     * @param settingKey 设置组 key
     * @return {@link SettingDefinitionType} 设置注册项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private SettingDefinitionType requiredType(String settingKey) {
        return SettingDefinitionType.ofKey(settingKey)
            .filter(type -> type.isModuleAvailable(capabilityRegistry::hasModule))
            .orElseThrow(() -> BizException.i18n("system.setting.item.not-found"));
    }

    /**
     * 保存租户过滤结果；空对象删除记录，否则更新记录
     *
     * @param existing 已有租户设置值
     * @param filtered 过滤后的字段对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private void persistFilteredTenantValue(SysSettingValue existing, ObjectNode filtered) {
        if (filtered.isEmpty()) {
            VersionChecks.assertUpdated(
                sysSettingValueRepository.removeByIdAndVersion(existing.getId(), existing.getVersion()));
            return;
        }
        existing.setSettingValue(JsonUtils.toJson(filtered));
        VersionChecks.assertUpdated(sysSettingValueRepository.update(existing));
    }
}
