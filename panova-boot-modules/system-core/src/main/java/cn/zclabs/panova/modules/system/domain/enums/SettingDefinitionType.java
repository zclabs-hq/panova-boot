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

package cn.zclabs.panova.modules.system.domain.enums;

import cn.zclabs.panova.common.enums.ContractEnum;
import cn.zclabs.panova.modules.system.api.enums.SettingFieldAccess;
import cn.zclabs.panova.modules.system.api.enums.SettingGroupType;
import cn.zclabs.panova.modules.system.domain.setting.*;
import lombok.Getter;

import java.lang.reflect.RecordComponent;
import java.util.*;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * 强类型设置注册表，定义设置组对象、默认值、分类和字段访问策略
 * <p>
 * 设置名称、设置组说明、字段名称与字段说明不在代码注册表中保存，统一由前端展示字典按稳定 key 解析
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@ContractEnum(code = "settingKey")
public enum SettingDefinitionType {

    /**
     * 系统外观
     */
    SYSTEM_APPEARANCE(
        SystemAppearanceSetting.SETTING_KEY,
        SettingGroupType.APPEARANCE,
        SensitiveLevel.NORMAL,
        SystemAppearanceSetting.class,
        SystemAppearanceSetting::defaultSetting,
        List.of(
            field("systemTitle", SettingFieldAccess.TENANT_EDITABLE),
            field("copyrightText", SettingFieldAccess.TENANT_EDITABLE),
            field("showCopyright", SettingFieldAccess.TENANT_EDITABLE))),

    /**
     * 偏好设置（用户界面偏好的默认值）
     */
    USER_PREFERENCE(
        UserPreferenceSetting.SETTING_KEY,
        SettingGroupType.APPEARANCE,
        SensitiveLevel.NORMAL,
        UserPreferenceSetting.class,
        UserPreferenceSetting::defaultSetting,
        List.of(
            field("themeMode", SettingFieldAccess.TENANT_EDITABLE),
            field("colorScheme", SettingFieldAccess.TENANT_EDITABLE),
            field("grayscale", SettingFieldAccess.TENANT_EDITABLE),
            field("colorWeak", SettingFieldAccess.TENANT_EDITABLE),
            field("appSize", SettingFieldAccess.TENANT_EDITABLE),
            field("fontFamily", SettingFieldAccess.TENANT_EDITABLE),
            field("fontWeightMode", SettingFieldAccess.TENANT_EDITABLE),
            field("radius", SettingFieldAccess.TENANT_EDITABLE),
            field("layout", SettingFieldAccess.TENANT_EDITABLE),
            field("navMode", SettingFieldAccess.TENANT_EDITABLE),
            field("headerFullWidth", SettingFieldAccess.TENANT_EDITABLE),
            field("sidebarWidth", SettingFieldAccess.TENANT_EDITABLE),
            field("sidebarDark", SettingFieldAccess.TENANT_EDITABLE),
            field("headerDark", SettingFieldAccess.TENANT_EDITABLE),
            field("locale", SettingFieldAccess.TENANT_EDITABLE),
            field("searchVisible", SettingFieldAccess.TENANT_EDITABLE),
            field("multiTabVisible", SettingFieldAccess.TENANT_EDITABLE),
            field("multiTabDraggable", SettingFieldAccess.TENANT_EDITABLE),
            field("multiTabMiddleClose", SettingFieldAccess.TENANT_EDITABLE),
            field("multiTabMode", SettingFieldAccess.TENANT_EDITABLE),
            field("multiTabGrouped", SettingFieldAccess.TENANT_EDITABLE),
            field("multiTabNumbered", SettingFieldAccess.TENANT_EDITABLE),
            field("timeZone", SettingFieldAccess.TENANT_EDITABLE))),

    /**
     * 页面水印
     */
    WATERMARK(
        WatermarkSetting.SETTING_KEY,
        SettingGroupType.APPEARANCE,
        SensitiveLevel.NORMAL,
        WatermarkSetting.class,
        WatermarkSetting::defaultSetting,
        List.of(
            field("enabled", SettingFieldAccess.TENANT_READ_ONLY),
            field("mode", SettingFieldAccess.TENANT_READ_ONLY),
            field("showName", SettingFieldAccess.TENANT_READ_ONLY),
            field("showAccount", SettingFieldAccess.TENANT_READ_ONLY),
            field("showTenant", SettingFieldAccess.TENANT_READ_ONLY),
            field("showTime", SettingFieldAccess.TENANT_READ_ONLY),
            field("timeFormat", SettingFieldAccess.TENANT_READ_ONLY))),

    /**
     * 密码安全策略；账号凭据在平台和所有租户间共用一份，策略只在平台级生效：字段访问级别锁定为租户只读，不采用租户值
     */
    PASSWORD_POLICY(PasswordSetting.SETTING_KEY, SettingGroupType.SECURITY,
        SensitiveLevel.SECURITY, PasswordSetting.class,
        PasswordSetting::defaultSetting,
        List.of(
            lockedField("minLength"),
            lockedField("requireUppercase"),
            lockedField("requireLowercase"),
            lockedField("requireNumber"),
            lockedField("requireSymbol"),
            lockedField("expireDays"),
            lockedField("expireRemindDays"),
            lockedField("requireChangeAfterReset"))),

    /**
     * 登录身份策略，含各扫码平台的登录配置；应用密钥保存密文，设置页只返回掩码
     */
    LOGIN_IDENTITY_POLICY(LoginIdentitySetting.SETTING_KEY, SettingGroupType.SECURITY,
        SensitiveLevel.SECURITY, LoginIdentitySetting.class,
        LoginIdentitySetting::defaultSetting,
        List.of(
            field("emailLoginEnabled", SettingFieldAccess.PLATFORM_ONLY),
            field("phoneLoginEnabled", SettingFieldAccess.PLATFORM_ONLY),
            field("rememberMeEnabled", SettingFieldAccess.PLATFORM_ONLY),
            field("wecomLogin", SettingFieldAccess.PLATFORM_ONLY),
            field("feishuLogin", SettingFieldAccess.PLATFORM_ONLY),
            field("dingtalkLogin", SettingFieldAccess.PLATFORM_ONLY),
            field("wechatLogin", SettingFieldAccess.PLATFORM_ONLY),
            field("unusualLoginAlertEnabled", SettingFieldAccess.PLATFORM_ONLY))),

    /**
     * 登录会话安全策略
     */
    LOGIN_SESSION_POLICY(LoginSessionSetting.SETTING_KEY, SettingGroupType.SECURITY,
        SensitiveLevel.SECURITY, LoginSessionSetting.class,
        LoginSessionSetting::defaultSetting,
        List.of(
            field("webMaxSessions", SettingFieldAccess.PLATFORM_ONLY),
            field("webRetentionMinutes", SettingFieldAccess.PLATFORM_ONLY),
            field("webSessionMinutes", SettingFieldAccess.PLATFORM_ONLY),
            field("mobileAppMaxSessions", SettingFieldAccess.PLATFORM_ONLY),
            field("mobileAppRetentionMinutes", SettingFieldAccess.PLATFORM_ONLY),
            field("miniProgramMaxSessions", SettingFieldAccess.PLATFORM_ONLY),
            field("miniProgramRetentionMinutes", SettingFieldAccess.PLATFORM_ONLY),
            field("pdaAppMaxSessions", SettingFieldAccess.PLATFORM_ONLY),
            field("pdaAppRetentionMinutes", SettingFieldAccess.PLATFORM_ONLY))),

    /**
     * 登录失败锁定策略
     */
    LOGIN_LOCK_POLICY(LoginLockSetting.SETTING_KEY, SettingGroupType.SECURITY,
        SensitiveLevel.SECURITY, LoginLockSetting.class,
        LoginLockSetting::defaultSetting,
        List.of(
            field("failureWindowMinutes", SettingFieldAccess.PLATFORM_ONLY),
            field("maxFailures", SettingFieldAccess.PLATFORM_ONLY),
            field("lockMinutes", SettingFieldAccess.PLATFORM_ONLY),
            field("maxLockMinutes", SettingFieldAccess.PLATFORM_ONLY))),

    /**
     * 登录人机验证策略
     */
    LOGIN_CAPTCHA_POLICY(LoginCaptchaSetting.SETTING_KEY, SettingGroupType.SECURITY,
        SensitiveLevel.SECURITY, LoginCaptchaSetting.class,
        LoginCaptchaSetting::defaultSetting,
        List.of(
            field("enabled", SettingFieldAccess.PLATFORM_ONLY),
            field("powMaxNumber", SettingFieldAccess.PLATFORM_ONLY),
            field("powTtlMinutes", SettingFieldAccess.PLATFORM_ONLY),
            field("accountCaptchaThreshold", SettingFieldAccess.PLATFORM_ONLY),
            field("ipCaptchaThreshold", SettingFieldAccess.PLATFORM_ONLY),
            field("ipFailureWindowMinutes", SettingFieldAccess.PLATFORM_ONLY),
            field("desktopCaptchaTypes", SettingFieldAccess.PLATFORM_ONLY),
            field("mobileCaptchaTypes", SettingFieldAccess.PLATFORM_ONLY),
            field("passTokenTtlMinutes", SettingFieldAccess.PLATFORM_ONLY))),

    /**
     * 验证码发送策略
     */
    VERIFY_CODE_POLICY(VerifyCodeSetting.SETTING_KEY, SettingGroupType.SECURITY,
        SensitiveLevel.SECURITY, VerifyCodeSetting.class,
        VerifyCodeSetting::defaultSetting,
        List.of(
            field("ttlMinutes", SettingFieldAccess.PLATFORM_ONLY),
            field("resendSeconds", SettingFieldAccess.PLATFORM_ONLY),
            field("maxAttempts", SettingFieldAccess.PLATFORM_ONLY),
            field("dailyLimitPerTarget", SettingFieldAccess.PLATFORM_ONLY),
            field("dailyLimitPerIp", SettingFieldAccess.PLATFORM_ONLY))),

    /**
     * IP 黑名单
     */
    IP_BLOCK_POLICY(IpBlockSetting.SETTING_KEY, SettingGroupType.SECURITY,
        SensitiveLevel.SECURITY, IpBlockSetting.class,
        IpBlockSetting::defaultSetting,
        List.of(
            field("rules", SettingFieldAccess.PLATFORM_ONLY))),

    /**
     * 平台代入安全策略
     */
    IMPERSONATION_POLICY(ImpersonationSetting.SETTING_KEY, SettingGroupType.SECURITY,
        SensitiveLevel.SECURITY, ImpersonationSetting.class,
        ImpersonationSetting::defaultSetting,
        List.of(
            field("tokenTtlMinutes", SettingFieldAccess.PLATFORM_ONLY))),

    /**
     * 高级筛选策略
     */
    TABLE_FILTER_POLICY(TableFilterSetting.SETTING_KEY, SettingGroupType.FEATURE,
        SensitiveLevel.NORMAL, TableFilterSetting.class,
        TableFilterSetting::defaultSetting,
        List.of(
            field("maxViewsPerTable", SettingFieldAccess.TENANT_READ_ONLY),
            field("maxRules", SettingFieldAccess.TENANT_READ_ONLY),
            field("maxDepth", SettingFieldAccess.TENANT_READ_ONLY),
            field("maxSorts", SettingFieldAccess.TENANT_READ_ONLY),
            field("maxMultiValues", SettingFieldAccess.TENANT_READ_ONLY))),

    /**
     * 工作区内导入导出任务的大小、并发，以及任务面板的时间范围
     */
    EXCEL_POLICY("system.excel", SettingGroupType.FEATURE, SensitiveLevel.NORMAL, ExcelSetting.class,
        ExcelSetting::defaultSetting, List.of(
        field("maxExportDocuments", SettingFieldAccess.TENANT_EDITABLE),
        field("zipPartMaxFiles", SettingFieldAccess.TENANT_EDITABLE),
        field("zipPartMaxMb", SettingFieldAccess.TENANT_EDITABLE),
        field("mergedPdfMaxPages", SettingFieldAccess.TENANT_EDITABLE),
        field("maxConcurrent", SettingFieldAccess.TENANT_EDITABLE),
        field("taskListDays", SettingFieldAccess.TENANT_EDITABLE))),

    /**
     * 文件上传规则：扩展名白名单、大小上限、分享期限、缩略图开关和打包上限；扩展名白名单关系到上传安全，打包上限关系到服务器负载，
     * 默认由平台统一管理，其余项租户可按需调整
     */
    FILE_UPLOAD_POLICY(FileUploadSetting.SETTING_KEY, SettingGroupType.FEATURE,
        SensitiveLevel.NORMAL, FileUploadSetting.class,
        FileUploadSetting::defaultSetting,
        List.of(
            field("allowedExtensions", SettingFieldAccess.TENANT_READ_ONLY),
            field("maxSizeMb", SettingFieldAccess.TENANT_EDITABLE),
            field("maxShareDays", SettingFieldAccess.TENANT_EDITABLE),
            field("thumbnailEnabled", SettingFieldAccess.TENANT_EDITABLE),
            field("zipMaxFiles", SettingFieldAccess.TENANT_READ_ONLY),
            field("zipMaxSizeMb", SettingFieldAccess.TENANT_READ_ONLY))),

    /**
     * 消息与邮件：系统访问地址、邮件页眉页脚、附件上限和发送明细保留天数；访问地址和页眉页脚租户可覆盖
     */
    MESSAGE_POLICY(MessageSetting.SETTING_KEY, SettingGroupType.FEATURE,
        SensitiveLevel.NORMAL, MessageSetting.class,
        MessageSetting::defaultSetting,
        List.of(
            field("accessUrl", SettingFieldAccess.TENANT_EDITABLE),
            field("emailLogoFileId", SettingFieldAccess.TENANT_EDITABLE),
            field("emailCompanyName", SettingFieldAccess.TENANT_EDITABLE),
            field("emailFooter", SettingFieldAccess.TENANT_EDITABLE),
            field("attachmentMaxCount", SettingFieldAccess.TENANT_READ_ONLY),
            field("attachmentMaxTotalMb", SettingFieldAccess.TENANT_READ_ONLY),
            field("deliveryRetentionDays", SettingFieldAccess.TENANT_READ_ONLY),
            field("tenantExpiryReminderDays", SettingFieldAccess.PLATFORM_ONLY))),


    /**
     * IP 白名单：平台配置保护平台后台，租户配置保护各自租户工作区，互不继承覆盖
     */
    IP_ALLOW_POLICY(IpAllowSetting.SETTING_KEY, SettingGroupType.SECURITY,
        SensitiveLevel.SECURITY, IpAllowSetting.class,
        IpAllowSetting::defaultSetting,
        List.of(
            field("enabled", SettingFieldAccess.TENANT_EDITABLE),
            field("scope", SettingFieldAccess.TENANT_EDITABLE),
            field("rules", SettingFieldAccess.TENANT_EDITABLE))),

    /**
     * 系统监控告警策略：资源阈值、连续超标次数、冷却期、实例失联超时和恢复通知，全部字段仅平台维护
     */
    MONITOR_ALERT_POLICY(MonitorAlertSetting.SETTING_KEY, SettingGroupType.FEATURE,
        SensitiveLevel.NORMAL, MonitorAlertSetting.class,
        MonitorAlertSetting::defaultSetting,
        List.of(
            field("enabled", SettingFieldAccess.PLATFORM_ONLY),
            field("cpuThresholdPercent", SettingFieldAccess.PLATFORM_ONLY),
            field("heapThresholdPercent", SettingFieldAccess.PLATFORM_ONLY),
            field("dbPoolUsageThresholdPercent", SettingFieldAccess.PLATFORM_ONLY),
            field("diskUsageThresholdPercent", SettingFieldAccess.PLATFORM_ONLY),
            field("errorRateThresholdPercent", SettingFieldAccess.PLATFORM_ONLY),
            field("errorRateMinRequests", SettingFieldAccess.PLATFORM_ONLY),
            field("consecutiveBreaches", SettingFieldAccess.PLATFORM_ONLY),
            field("cooldownMinutes", SettingFieldAccess.PLATFORM_ONLY),
            field("instanceOfflineSeconds", SettingFieldAccess.PLATFORM_ONLY),
            field("notifyOnRecovery", SettingFieldAccess.PLATFORM_ONLY))),

    /**
     * 通用回收站策略：回收站记录自动物理清理前的保留天数，租户可按需调整
     */
    RECYCLE_BIN_POLICY(RecycleBinSetting.SETTING_KEY, SettingGroupType.FEATURE,
        SensitiveLevel.NORMAL, RecycleBinSetting.class,
        RecycleBinSetting::defaultSetting,
        List.of(
            field("retentionDays", SettingFieldAccess.TENANT_EDITABLE)));

    /**
     * 设置定义的唯一键
     */
    @Getter
    private final String settingKey;

    /**
     * 设置在管理页面中所属的分组
     */
    @Getter
    private final SettingGroupType group;

    /**
     * 设置值的敏感等级
     */
    @Getter
    private final SensitiveLevel sensitiveLevel;

    /**
     * 设置值绑定和校验使用的 Java 类型
     */
    @Getter
    private final Class<?> valueType;

    /**
     * 生成独立默认设置对象，避免不同调用共享可变实例
     */
    private final Supplier<Object> defaultValueSupplier;

    /**
     * 设置允许配置的字段及其约束
     */
    @Getter
    private final List<SettingFieldDefinition> fields;

    /**
     * 依赖的可选业务模块编码，核心系统设置项为 {@code null}
     */
    @Getter
    private final String requiredModule;

    /**
     * 初始化核心系统设置项定义
     *
     * @param settingKey           设置项标识
     * @param group                设置分组
     * @param sensitiveLevel       敏感级别
     * @param valueType            设置值类型
     * @param defaultValueSupplier 默认设置对象工厂
     * @param fields               可配置字段定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    SettingDefinitionType(String settingKey, SettingGroupType group,
                          SensitiveLevel sensitiveLevel, Class<?> valueType, Supplier<Object> defaultValueSupplier,
                          List<SettingFieldDefinition> fields) {
        this(settingKey, group, sensitiveLevel, valueType, defaultValueSupplier, fields, null);
    }

    /**
     * 初始化设置项定义
     *
     * @param settingKey           设置项标识
     * @param group                设置分组
     * @param sensitiveLevel       敏感级别
     * @param valueType            设置值类型
     * @param defaultValueSupplier 默认设置对象工厂
     * @param fields               可配置字段定义
     * @param requiredModule       依赖的可选业务模块编码，为空表示核心系统设置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    SettingDefinitionType(String settingKey, SettingGroupType group,
                          SensitiveLevel sensitiveLevel, Class<?> valueType, Supplier<Object> defaultValueSupplier,
                          List<SettingFieldDefinition> fields, String requiredModule) {
        this.settingKey = settingKey;
        this.group = group;
        this.sensitiveLevel = sensitiveLevel;
        this.valueType = valueType;
        this.defaultValueSupplier = defaultValueSupplier;
        this.fields = List.copyOf(fields);
        this.requiredModule = requiredModule;
        validateRecordFields(valueType, fields);
    }

    /**
     * 创建设置字段定义
     *
     * @param fieldKey      字段 key
     * @param defaultAccess 默认访问级别
     * @return {@link SettingFieldDefinition} 设置字段定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static SettingFieldDefinition field(String fieldKey, SettingFieldAccess defaultAccess) {
        return new SettingFieldDefinition(fieldKey, defaultAccess, false);
    }

    /**
     * 声明访问级别锁定的字段：平台不能调整访问级别，所有租户统一使用平台值
     *
     * @param fieldKey record 字段名
     * @return {@link SettingFieldDefinition} 字段定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static SettingFieldDefinition lockedField(String fieldKey) {
        return new SettingFieldDefinition(fieldKey, SettingFieldAccess.TENANT_READ_ONLY, true);
    }

    /**
     * 校验设置注册字段与 record 组件完全一致，防止运行时转换遗漏字段
     *
     * @param valueType 设置值 record 类型
     * @param fields    注册字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static void validateRecordFields(Class<?> valueType, List<SettingFieldDefinition> fields) {
        // 设置值类型必须是 record，否则 getRecordComponents() 返回 null 会在枚举初始化期空指针
        if (!valueType.isRecord()) {
            throw new IllegalStateException("设置值类型必须是 record, type=%s".formatted(valueType.getSimpleName()));
        }
        List<String> registeredKeys = fields.stream().map(SettingFieldDefinition::fieldKey).toList();
        Set<String> registeredFields = Set.copyOf(registeredKeys);
        // 转换为 Set 前检查数量，避免重复字段被静默去重
        if (registeredKeys.size() != registeredFields.size()) {
            throw new IllegalStateException("设置字段重复注册, type=%s".formatted(valueType.getSimpleName()));
        }
        Set<String> recordFields = Arrays.stream(valueType.getRecordComponents())
            .map(RecordComponent::getName)
            .collect(Collectors.toSet());
        if (!recordFields.equals(registeredFields)) {
            throw new IllegalStateException("设置字段注册与 record 不一致, type=%s".formatted(valueType.getSimpleName()));
        }
    }

    /**
     * @return {@link Object} 新建的默认强类型设置值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public Object defaultValue() {
        return defaultValueSupplier.get();
    }

    /**
     * @return {@link Map} 按注册顺序排列的默认字段访问策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public Map<String, SettingFieldAccess> defaultFieldAccess() {
        Map<String, SettingFieldAccess> access = new LinkedHashMap<>();
        fields.forEach(field -> access.put(field.fieldKey(), field.defaultAccess()));
        return access;
    }

    /**
     * 按稳定 key 查找注册设置组
     *
     * @param settingKey 设置组 key
     * @return {@link Optional} 注册设置组；不存在时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public static Optional<SettingDefinitionType> ofKey(String settingKey) {
        return Arrays.stream(values()).filter(type -> type.settingKey.equals(settingKey)).findFirst();
    }

    /**
     * @return {@link Set} 全部注册设置组 key
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public static Set<String> registeredKeys() {
        return Arrays.stream(values()).map(SettingDefinitionType::getSettingKey).collect(Collectors.toUnmodifiableSet());
    }

    /**
     * 判断当前设置项依赖的业务模块是否已装配
     *
     * @param modulePresent 判断模块是否已装配的断言
     * @return {@code boolean} 核心系统设置或所属模块已装配时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public boolean isModuleAvailable(Predicate<String> modulePresent) {
        return requiredModule == null || modulePresent.test(requiredModule);
    }

    /**
     * 列出当前已装配模块可用的设置注册项
     *
     * @param modulePresent 判断模块是否已装配的断言
     * @return {@link List} 可用设置注册项列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public static List<SettingDefinitionType> availableTypes(Predicate<String> modulePresent) {
        return Arrays.stream(values())
            .filter(type -> type.isModuleAvailable(modulePresent))
            .toList();
    }

    /**
     * 列出当前已装配模块可用的设置组 key
     *
     * @param modulePresent 判断模块是否已装配的断言
     * @return {@link Set} 可用设置组 key 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public static Set<String> availableKeys(Predicate<String> modulePresent) {
        return availableTypes(modulePresent).stream()
            .map(SettingDefinitionType::getSettingKey)
            .collect(Collectors.toUnmodifiableSet());
    }
}
