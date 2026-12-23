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
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.api.enums.SettingFieldAccess;
import cn.zclabs.panova.modules.system.application.dto.setting.SysSettingFieldAccessSaveDTO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingAccessVO;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingDefinition;
import cn.zclabs.panova.modules.system.domain.enums.SettingDefinitionType;
import cn.zclabs.panova.modules.system.domain.setting.SettingFieldDefinition;
import cn.zclabs.panova.modules.system.infrastructure.cache.SettingViewCache;
import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * 设置字段访问配置应用服务，负责策略更新与租户历史字段清理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Service
@RequiredArgsConstructor
public class SysSettingFieldAccessService {

    private final SysSettingDefinitionService sysSettingDefinitionService;
    private final SysSettingValueService sysSettingValueService;

    private final OperationLogRecorder operationLog;

    private final SettingViewCache settingViewCache;

    private final CapabilityRegistry capabilityRegistry;

    /**
     * 列出全部注册设置组的字段访问策略
     *
     * @return {@link List} 字段访问配置结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public List<SysSettingAccessVO> listFieldAccess() {
        return sysSettingDefinitionService.listFieldAccess();
    }

    /**
     * 批量更新字段访问策略；收紧策略时同步清除不再属于租户的历史字段值
     *
     * @param saveDTO 保存请求
     * @return {@code boolean} true 表示保存完成
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public boolean updateFieldAccess(SysSettingFieldAccessSaveDTO saveDTO) {
        // 1. 校验当前已装配模块可用的全部设置组及每项版本号，先验版本再判无变化
        Set<String> availableKeys = SettingDefinitionType.availableKeys(capabilityRegistry::hasModule);
        Set<String> submittedKeys = new HashSet<>();
        List<SettingFieldAccessChange> changes = new ArrayList<>();
        for (SysSettingFieldAccessSaveDTO.Entry entry : saveDTO.settings()) {
            if (!submittedKeys.add(entry.settingKey())) {
                throw BizException.i18n("system.setting.field-access.duplicate");
            }
            SettingDefinitionType type = SettingDefinitionType.ofKey(entry.settingKey())
                .filter(candidate -> candidate.isModuleAvailable(capabilityRegistry::hasModule))
                .orElseThrow(() -> BizException.i18n("system.setting.item.not-found"));
            assertLockedAccessUnchanged(type, entry.fieldAccess());
            SysSettingDefinition definition = sysSettingDefinitionService.getRequired(type);
            VersionChecks.assertMatches(definition.getVersion(), entry.version());
            Map<String, SettingFieldAccess> current = sysSettingDefinitionService.getFieldAccess(type, definition);
            List<String> purgeFields = type.getFields().stream()
                .map(SettingFieldDefinition::fieldKey)
                .filter(fieldKey -> shouldPurge(current.get(fieldKey), entry.fieldAccess().get(fieldKey)))
                .toList();
            if (!current.equals(entry.fieldAccess())) {
                changes.add(new SettingFieldAccessChange(type, definition, entry.fieldAccess(), purgeFields));
            }
        }
        if (!submittedKeys.equals(availableKeys)) {
            throw BizException.i18n("system.setting.field-access.incomplete");
        }

        if (changes.isEmpty()) {
            return true;
        }

        // 2. 在同一事务中更新字段权限并清除租户中不再允许保留的字段值
        for (SettingFieldAccessChange change : changes) {
            sysSettingDefinitionService.updateFieldAccess(change.type(), change.definition(), change.fieldAccess());
            sysSettingValueService.removeTenantFields(change.type(), change.purgeFields());
            operationLog.update(change.type().getSettingKey(), change.type().getSettingKey())
                .record("system.operation.setting.field-access");
        }

        // 3. 权限变化会影响全部设置视图，即使没有清理租户字段，也须在提交后清除全部设置缓存
        settingViewCache.evictAllAfterCommit();
        return true;
    }

    /**
     * 锁定字段只能提交代码固定的访问级别，例如密码策略统一由平台生效
     *
     * @param type        设置注册项
     * @param fieldAccess 本次提交的字段访问级别
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private void assertLockedAccessUnchanged(SettingDefinitionType type, Map<String, SettingFieldAccess> fieldAccess) {
        boolean changed = type.getFields().stream()
            .filter(SettingFieldDefinition::accessLocked)
            .anyMatch(field -> fieldAccess.get(field.fieldKey()) != field.defaultAccess());
        if (changed) {
            throw BizException.i18n("system.setting.field-access.locked");
        }
    }

    /**
     * 判断访问策略变化是否需要清除历史租户字段
     *
     * @param current 当前访问级别
     * @param next    新访问级别
     * @return {@code boolean} true 表示历史租户字段不能继续生效
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private boolean shouldPurge(SettingFieldAccess current, SettingFieldAccess next) {
        if (ObjectUtils.isEmpty(current) || ObjectUtils.isEmpty(next) || current == next) {
            return false;
        }
        return next == SettingFieldAccess.PLATFORM_ONLY
            || (current == SettingFieldAccess.TENANT_EDITABLE && next == SettingFieldAccess.TENANT_READ_ONLY);
    }

    /**
     * 单个设置组的字段访问变更，供本次批量更新使用
     *
     * @param type        设置注册项
     * @param definition  对应的设置定义记录
     * @param fieldAccess 新访问策略
     * @param purgeFields 需要从租户值清除的字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private record SettingFieldAccessChange(SettingDefinitionType type, SysSettingDefinition definition,
                                            Map<String, SettingFieldAccess> fieldAccess,
                                            List<String> purgeFields) {
    }
}
