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
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.modules.system.api.enums.SettingFieldAccess;
import cn.zclabs.panova.modules.system.api.setting.spi.PlatformSetting;
import cn.zclabs.panova.modules.system.application.assembler.SysSettingDefinitionAssembler;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingAccessVO;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingDefinition;
import cn.zclabs.panova.modules.system.domain.enums.SettingDefinitionType;
import cn.zclabs.panova.modules.system.domain.repository.SysSettingDefinitionRepository;
import cn.zclabs.panova.modules.system.domain.setting.SettingFieldDefinition;
import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 强类型设置定义应用服务，负责读取与校验字段访问策略
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysSettingDefinitionService {

    private final SysSettingDefinitionRepository sysSettingDefinitionRepository;

    private final SysSettingDefinitionAssembler sysSettingDefinitionAssembler;

    private final CapabilityRegistry capabilityRegistry;
    private final List<PlatformSetting<?>> platformSettings;

    /**
     * 仅返回当前装配的插件设置，不从历史配置反推已安装模块
     *
     * @return {@link List} 平台设置注册项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    public List<PlatformSetting<?>> platformSettings() {
        return List.copyOf(platformSettings);
    }

    /**
     * 插件卸载后即使库中保留取值也不允许继续读写
     *
     * @param key 设置键
     * @return {@link Optional} 已装配的注册项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    public Optional<PlatformSetting<?>> platformSetting(String key) {
        return platformSettings.stream().filter(setting -> setting.key().equals(key)).findFirst();
    }

    /**
     * 根据 setting key 获取启用定义
     *
     * @param settingKey 设置组 key
     * @return {@link SysSettingDefinition} 启用定义；不存在或禁用时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public SysSettingDefinition getEnabledByKey(String settingKey) {
        SysSettingDefinition definition = sysSettingDefinitionRepository.findByKey(settingKey);
        if (ObjectUtils.isEmpty(definition) || definition.isDisabled()) {
            return null;
        }
        return definition;
    }

    /**
     * 按设置键批量查询定义（含启用状态供调用方核对），用于构建编辑元数据快照
     *
     * @param settingKeys 设置键集合
     * @return {@link Map} 设置键到定义实体的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public Map<String, SysSettingDefinition> mapByKeys(Collection<String> settingKeys) {
        if (ObjectUtils.isEmpty(settingKeys)) {
            return Map.of();
        }
        return sysSettingDefinitionRepository.findByKeys(settingKeys).stream()
            .collect(Collectors.toMap(SysSettingDefinition::getSettingKey, definition -> definition));
    }

    /**
     * 获取已注册设置组的启用定义，缺失时拒绝继续处理
     *
     * @param type 设置注册项
     * @return {@link SysSettingDefinition} 启用定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public SysSettingDefinition getRequired(SettingDefinitionType type) {
        SysSettingDefinition definition = getEnabledByKey(type.getSettingKey());
        if (ObjectUtils.isEmpty(definition)) {
            throw BizException.i18n("system.setting.definition.not-initialized");
        }
        return definition;
    }

    /**
     * 一次查询读取当前已装配模块可用的注册设置组，逐项校验是否存在且启用
     * 缺失或禁用时沿用单项读取的业务异常
     *
     * @return {@link Map} 注册项到已启用定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public Map<SettingDefinitionType, SysSettingDefinition> getRequiredRegistered() {
        List<SettingDefinitionType> availableTypes = SettingDefinitionType.availableTypes(capabilityRegistry::hasModule);
        Set<String> availableKeys = availableTypes.stream()
            .map(SettingDefinitionType::getSettingKey)
            .collect(Collectors.toUnmodifiableSet());
        Map<String, SysSettingDefinition> byKey = sysSettingDefinitionRepository
            .findByKeys(availableKeys).stream()
            .collect(Collectors.toMap(SysSettingDefinition::getSettingKey, definition -> definition));
        Map<SettingDefinitionType, SysSettingDefinition> result = new EnumMap<>(SettingDefinitionType.class);
        for (SettingDefinitionType type : availableTypes) {
            SysSettingDefinition definition = byKey.get(type.getSettingKey());
            if (definition == null || definition.isDisabled()) {
                throw BizException.i18n("system.setting.definition.not-initialized");
            }
            result.put(type, definition);
        }
        return result;
    }

    /**
     * 获取设置组当前字段访问策略
     *
     * @param type 设置注册项
     * @return {@link Map} 按代码字段顺序排列的访问策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public Map<String, SettingFieldAccess> getFieldAccess(SettingDefinitionType type) {
        return parseFieldAccess(getRequired(type), type);
    }

    /**
     * 从已经校验的定义解析字段权限，与默认值读取共用同一条数据库记录
     *
     * @param type       设置注册项
     * @param definition 已校验的定义实体
     * @return {@link Map} 字段访问策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public Map<String, SettingFieldAccess> getFieldAccess(SettingDefinitionType type,
                                                          SysSettingDefinition definition) {
        return parseFieldAccess(definition, type);
    }

    /**
     * 列出平台字段访问配置界面需要的设置组和字段，跳过未装配业务模块的设置组
     *
     * @return {@link List} 字段访问配置结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public List<SysSettingAccessVO> listFieldAccess() {
        List<SettingDefinitionType> availableTypes = SettingDefinitionType.availableTypes(capabilityRegistry::hasModule);
        Map<String, SysSettingDefinition> definitionsByKey = mapByKeys(
            availableTypes.stream().map(SettingDefinitionType::getSettingKey).toList());
        return availableTypes.stream().map(type -> {
            SysSettingDefinition definition = definitionsByKey.get(type.getSettingKey());
            Map<String, SettingFieldAccess> access = fieldAccessOrDefault(type, definition);
            List<SysSettingAccessVO.Field> fields = type.getFields().stream()
                .map(field -> sysSettingDefinitionAssembler.toFieldAccessVO(field, access.get(field.fieldKey())))
                .toList();
            Integer version = definition == null || definition.isDisabled() ? null : definition.getVersion();
            return sysSettingDefinitionAssembler.toAccessVO(type, fields, version);
        }).toList();
    }

    /**
     * 读取设置组字段访问策略，单个设置组定义缺失或存储 JSON 损坏时回退代码注册表默认值
     * 单个设置组数据异常时仍可打开字段访问配置页，并通过重新保存修复
     *
     * @param type       设置注册项
     * @param definition 已查出的定义实体，可为空
     * @return {@link Map} 该设置组的字段访问策略；解析失败时为代码默认值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private Map<String, SettingFieldAccess> fieldAccessOrDefault(SettingDefinitionType type,
                                                                 SysSettingDefinition definition) {
        if (definition == null || definition.isDisabled()) {
            return type.defaultFieldAccess();
        }
        try {
            return getFieldAccess(type, definition);
        } catch (BizException | IllegalStateException ex) {
            log.warn("设置字段访问配置解析失败，回退代码默认值: settingKey={}", type.getSettingKey(), ex);
            return type.defaultFieldAccess();
        }
    }

    /**
     * 更新单个设置组的完整字段访问策略，使用调用方已核对版本的定义实体
     *
     * @param type        设置注册项
     * @param definition  已校验版本的定义实体
     * @param fieldAccess 完整字段访问策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public void updateFieldAccess(SettingDefinitionType type, SysSettingDefinition definition,
                                  Map<String, SettingFieldAccess> fieldAccess) {
        Set<String> expectedFields = type.getFields().stream()
            .map(SettingFieldDefinition::fieldKey)
            .collect(Collectors.toSet());
        if (ObjectUtils.isEmpty(fieldAccess)
            || !expectedFields.equals(fieldAccess.keySet())
            || fieldAccess.containsValue(null)) {
            throw BizException.i18n("system.setting.field-access.incomplete");
        }

        // 按注册顺序重新组装访问策略，避免前端乱序提交导致数据库 JSON 顺序与注册表不一致
        Map<String, SettingFieldAccess> orderedAccess = new LinkedHashMap<>();
        type.getFields().forEach(field -> orderedAccess.put(field.fieldKey(), fieldAccess.get(field.fieldKey())));
        definition.setFieldAccess(JsonUtils.toJson(orderedAccess));
        // 版本冲突时立即拒绝，防止定义未更新却继续清理租户历史字段
        VersionChecks.assertUpdated(sysSettingDefinitionRepository.update(definition));
    }

    /**
     * 将数据库 JSON 转换为注册字段对应的访问策略
     *
     * @param definition 设置定义
     * @param type       设置注册项
     * @return {@link Map} 按注册顺序排列的访问策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private Map<String, SettingFieldAccess> parseFieldAccess(SysSettingDefinition definition, SettingDefinitionType type) {
        ObjectNode accessNode = JsonUtils.toObjectNode(definition.getFieldAccess());
        if (ObjectUtils.isEmpty(accessNode)) {
            throw new IllegalStateException("设置字段访问配置格式不正确, settingKey=%s".formatted(type.getSettingKey()));
        }

        Map<String, SettingFieldAccess> access = new LinkedHashMap<>();
        // 未锁定的字段必须配置合法访问级别，缺失或不合法时抛出异常，由调用方处理
        type.getFields().forEach(field -> {
            // 锁定字段的访问级别以代码为准，库里的旧配置不再生效
            if (field.accessLocked()) {
                access.put(field.fieldKey(), field.defaultAccess());
                return;
            }

            JsonNode configured = accessNode.get(field.fieldKey());
            if (ObjectUtils.isEmpty(configured)) {
                throw new IllegalStateException("设置字段访问配置缺失, settingKey=%s, fieldKey=%s"
                    .formatted(type.getSettingKey(), field.fieldKey()));
            }

            try {
                access.put(field.fieldKey(), SettingFieldAccess.valueOf(configured.asString()));
            } catch (IllegalArgumentException exception) {
                throw new IllegalStateException("设置字段访问级别不正确, settingKey=%s, fieldKey=%s".formatted(type.getSettingKey(), field.fieldKey()), exception);
            }
        });
        return access;
    }
}
