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

package cn.zclabs.panova.modules.system.infrastructure.startup;

import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.modules.system.api.enums.SettingFieldAccess;
import cn.zclabs.panova.modules.system.api.enums.SettingGroupType;
import cn.zclabs.panova.modules.system.api.setting.spi.PlatformSetting;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingDefinition;
import cn.zclabs.panova.modules.system.domain.enums.SensitiveLevel;
import cn.zclabs.panova.modules.system.domain.enums.SettingDefinitionType;
import cn.zclabs.panova.modules.system.domain.repository.SysSettingDefinitionRepository;
import cn.zclabs.panova.modules.system.domain.setting.SettingFieldDefinition;
import cn.zclabs.panova.modules.system.infrastructure.cache.SettingViewCache;
import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import com.google.common.collect.Maps;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 启动时将代码注册的强类型设置组同步为数据库定义
 * <p>
 * 分类、敏感等级与默认值由代码维护；字段访问级别属于运行态配置，启动同步只为新增字段补入初始值，
 * 不覆盖平台管理员已经调整过的访问级别，也不处理注册表之外的数据库定义
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SettingDefinitionSynchronizer implements ApplicationRunner {

    private final SysSettingDefinitionRepository sysSettingDefinitionRepository;

    private final SettingViewCache settingViewCache;

    private final CapabilityRegistry capabilityRegistry;

    private final TransactionOperations transactionOperations;
    private final List<PlatformSetting<?>> platformSettings;

    /**
     * 将数据库中的设置定义与代码注册表同步，并批量写入新增或变更项
     *
     * @param args 启动参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Override
    public void run(@NonNull ApplicationArguments args) {
        // 1. 建立数据库现有定义索引，只与当前已装配模块可用的代码注册项逐一核对
        List<SettingDefinitionType> registeredTypes = SettingDefinitionType.availableTypes(capabilityRegistry::hasModule);
        Map<String, SysSettingDefinition> existingByKey = Maps.uniqueIndex(
            sysSettingDefinitionRepository.findAll(), SysSettingDefinition::getSettingKey);

        // 2. 先完成全部定义的校验与变更归类，避免后续校验失败时产生部分写入
        Map<DefinitionChangeType, List<SysSettingDefinition>> definitionsByChange = registeredTypes.stream()
            .map(type -> toDefinitionChange(existingByKey.get(type.getSettingKey()), type))
            .flatMap(Optional::stream)
            .collect(Collectors.groupingBy(DefinitionChange::type,
                () -> new EnumMap<>(DefinitionChangeType.class),
                Collectors.mapping(DefinitionChange::definition, Collectors.toList())));
        Set<String> keys = new HashSet<>(SettingDefinitionType.registeredKeys());
        for (PlatformSetting<?> setting : platformSettings) {
            if (!keys.add(setting.key())) {
                throw new IllegalStateException("设置键重复 " + setting.key());
            }
            registerPlatformSetting(setting, existingByKey.get(setting.key()), definitionsByChange);
        }
        List<SysSettingDefinition> toSave = definitionsByChange.getOrDefault(DefinitionChangeType.INSERT, List.of());
        List<SysSettingDefinition> toUpdate = definitionsByChange.getOrDefault(DefinitionChangeType.UPDATE, List.of());

        // 3. 批量写入变更（各写入独立包入事务，满足变更追踪拦截器事务要求），多实例并发创建时由 setting_key 唯一索引处理冲突
        if (!toUpdate.isEmpty()) {
            transactionOperations.executeWithoutResult(status -> {
                if (!sysSettingDefinitionRepository.updateAll(toUpdate)) {
                    throw new IllegalStateException("设置定义批量更新失败，存在并发修改: keys="
                        + toUpdate.stream().map(SysSettingDefinition::getSettingKey).toList());
                }
            });
        }
        if (!toSave.isEmpty()) {
            try {
                transactionOperations.executeWithoutResult(status -> sysSettingDefinitionRepository.saveAll(toSave));
            } catch (DuplicateKeyException exception) {
                log.warn("设置定义补建遇到并发，其他实例已完成插入: table=sys_setting_definition, keys={}",
                    toSave.stream().map(SysSettingDefinition::getSettingKey).toList());
            }
        }

        // 4. 定义里的默认值和字段权限会影响设置视图；有变更时让所有节点的设置缓存失效，
        //    否则滚动发布期间还没重启的节点会一直用旧视图，直到缓存过期
        if (!toUpdate.isEmpty() || !toSave.isEmpty()) {
            settingViewCache.evictAllAfterCommit();
        }
        log.info("设置注册表同步完成, registered={}, inserted={}, updated={}", registeredTypes.size() + platformSettings.size(), toSave.size(), toUpdate.size());
    }

    /**
     * 插件配置只允许平台维护，沿用已有的批量同步及缓存失效流程
     *
     * @param setting  插件声明的设置
     * @param existing 历史定义，首次安装时为空
     * @param changes  本次启动需新增或更新的定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    private void registerPlatformSetting(PlatformSetting<?> setting, SysSettingDefinition existing,
                                         Map<DefinitionChangeType, List<SysSettingDefinition>> changes) {
        Map<String, String> access = new LinkedHashMap<>();
        for (var field : setting.type().getRecordComponents()) {
            access.put(field.getName(), SettingFieldAccess.PLATFORM_ONLY.name());
        }
        SysSettingDefinition row = existing == null
            ? SysSettingDefinition.builder().settingKey(setting.key()).build() : existing;
        boolean changed = replaceIfDifferent(row.getSettingGroup(), SettingGroupType.FEATURE.getCode(), row::setSettingGroup);
        changed |= replaceIfDifferent(row.getSensitiveLevel(), SensitiveLevel.NORMAL.getCode(), row::setSensitiveLevel);
        changed |= replaceIfDifferent(row.getDefaultValue(), JsonUtils.toJson(setting.defaults()), row::setDefaultValue);
        changed |= replaceIfDifferent(row.getFieldAccess(), JsonUtils.toJson(access), row::setFieldAccess);
        changed |= replaceIfDifferent(row.getStatus(), CommonStatus.ENABLED.getCode(), row::setStatus);
        if (changed) {
            DefinitionChangeType change = existing == null ? DefinitionChangeType.INSERT : DefinitionChangeType.UPDATE;
            changes.computeIfAbsent(change, ignored -> new ArrayList<>()).add(row);
        }
    }

    /**
     * 对账单个注册定义，仅返回需要持久化的新增或更新项
     *
     * @param existing 数据库存量定义；不存在时为 {@code null}
     * @param type     设置注册项
     * @return {@link Optional} 待持久化变更；无需写入时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private Optional<DefinitionChange> toDefinitionChange(SysSettingDefinition existing,
                                                          SettingDefinitionType type) {
        if (ObjectUtils.isEmpty(existing)) {
            return Optional.of(new DefinitionChange(buildDefinition(type), DefinitionChangeType.INSERT));
        }
        if (applyCodeOwnedFields(existing, type)) {
            return Optional.of(new DefinitionChange(existing, DefinitionChangeType.UPDATE));
        }
        return Optional.empty();
    }

    /**
     * 根据代码注册项构造首次插入的设置定义
     *
     * @param type 设置注册项
     * @return {@link SysSettingDefinition} 设置定义实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private SysSettingDefinition buildDefinition(SettingDefinitionType type) {
        return SysSettingDefinition.builder()
            .settingKey(type.getSettingKey())
            .settingGroup(type.getGroup().getCode())
            .sensitiveLevel(type.getSensitiveLevel().getCode())
            .defaultValue(JsonUtils.toJson(type.defaultValue()))
            .fieldAccess(JsonUtils.toJson(type.defaultFieldAccess()))
            .status(CommonStatus.ENABLED.getCode())
            .build();
    }

    /**
     * 同步代码拥有的定义字段，并为新注册字段补入默认访问级别
     *
     * @param existing 数据库存量定义
     * @param type     设置注册项
     * @return {@code boolean} true 表示定义发生变化
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private boolean applyCodeOwnedFields(SysSettingDefinition existing, SettingDefinitionType type) {
        boolean changed = false;
        changed |= replaceIfDifferent(existing.getSettingGroup(), type.getGroup().getCode(), existing::setSettingGroup);
        changed |= replaceIfDifferent(existing.getSensitiveLevel(), type.getSensitiveLevel().getCode(), existing::setSensitiveLevel);
        changed |= replaceIfDifferent(existing.getDefaultValue(), JsonUtils.toJson(type.defaultValue()), existing::setDefaultValue);

        String completedAccess = completeFieldAccess(existing.getFieldAccess(), type);
        changed |= replaceIfDifferent(existing.getFieldAccess(), completedAccess, existing::setFieldAccess);
        if (existing.isDisabled()) {
            existing.setStatus(CommonStatus.ENABLED.getCode());
            changed = true;
        }
        return changed;
    }

    /**
     * 校验已配置字段访问级别，并为代码新增字段补入初始值
     *
     * @param fieldAccess 数据库字段访问 JSON
     * @param type        设置注册项
     * @return {@link String} 补齐后的字段访问 JSON
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private String completeFieldAccess(String fieldAccess, SettingDefinitionType type) {
        ObjectNode accessNode = JsonUtils.toObjectNode(fieldAccess);
        if (ObjectUtils.isEmpty(accessNode)) {
            throw new IllegalStateException("设置字段访问配置格式不正确, settingKey=%s".formatted(type.getSettingKey()));
        }
        // 只补新字段的缺省访问级别；已有配置必须可解析，不能静默覆盖管理员设置
        for (SettingFieldDefinition field : type.getFields()) {
            JsonNode configured = accessNode.get(field.fieldKey());
            if (ObjectUtils.isEmpty(configured)) {
                accessNode.put(field.fieldKey(), field.defaultAccess().name());
                continue;
            }
            try {
                SettingFieldAccess.valueOf(configured.asString());
            } catch (IllegalArgumentException exception) {
                throw new IllegalStateException("设置字段访问级别不正确, settingKey=%s, fieldKey=%s"
                    .formatted(type.getSettingKey(), field.fieldKey()), exception);
            }
        }
        return JsonUtils.toJson(accessNode);
    }

    /**
     * 值变化时调用写入函数
     *
     * @param current  当前值
     * @param expected 期望值
     * @param setter   写入函数
     * @param <T>      值类型
     * @return {@code boolean} true 表示发生替换
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private <T> boolean replaceIfDifferent(T current, T expected, java.util.function.Consumer<T> setter) {
        if (Objects.equals(current, expected)) {
            return false;
        }
        setter.accept(expected);
        return true;
    }

    /**
     * 设置定义的持久化变更
     *
     * @param definition 设置定义
     * @param type       变更类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private record DefinitionChange(SysSettingDefinition definition, DefinitionChangeType type) {
    }

    /**
     * 设置定义的持久化变更类型
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private enum DefinitionChangeType {
        /**
         * 数据库尚无该设置定义，需要新增
         */
        INSERT,
        /**
         * 已有设置定义与代码登记不一致，需要更新
         */
        UPDATE
    }
}
