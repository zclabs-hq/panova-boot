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

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.dto.IdVersionDTO;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.CollectionUtils;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.scaffold.AbstractService;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.modules.system.api.customfield.spi.CustomFieldEntityProvider;
import cn.zclabs.panova.modules.system.api.enums.CustomFieldType;
import cn.zclabs.panova.modules.system.application.assembler.SysCustomFieldDefAssembler;
import cn.zclabs.panova.modules.system.application.dto.customfield.SysCustomFieldDefCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.customfield.SysCustomFieldDefQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.customfield.SysCustomFieldDefStatusDTO;
import cn.zclabs.panova.modules.system.application.dto.customfield.SysCustomFieldDefUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.customfield.SysCustomFieldDefVO;
import cn.zclabs.panova.modules.system.controller.vo.customfield.SysCustomFieldEntityVO;
import cn.zclabs.panova.modules.system.domain.entity.SysCustomFieldDef;
import cn.zclabs.panova.modules.system.domain.entity.SysDict;
import cn.zclabs.panova.modules.system.domain.entity.SysRole;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleFieldRule;
import cn.zclabs.panova.modules.system.domain.repository.SysCustomFieldDefRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysDictRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleFieldRuleRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleRepository;
import cn.zclabs.panova.modules.system.infrastructure.customfield.CustomFieldEntityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.FieldPermissionCatalog;
import com.google.common.collect.Maps;
import com.google.common.collect.Multimaps;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 租户自定义字段定义应用服务，仅在租户工作区开放管理与查询
 * <p>
 * 写操作使用 {@code SERIALIZABLE} 事务，与角色字段授权写入互斥，防止关闭字段权限或删除定义时漏检并发新增限制
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Service
@RequiredArgsConstructor
public class SysCustomFieldDefService
    extends AbstractService<SysCustomFieldDef, SysCustomFieldDefVO, SysCustomFieldDefQueryDTO,
    SysCustomFieldDefCreateDTO, SysCustomFieldDefUpdateDTO, SysCustomFieldDefRepository> {

    /**
     * 调整字段权限开关或删除受控字段定义时要求的额外授权权限码
     */
    private static final String FIELD_RULE_SAVE_PERMISSION = "sys:role:field-rule:save";

    private final CustomFieldEntityRegistry customFieldEntityRegistry;
    private final FieldPermissionRegistry fieldPermissionRegistry;

    private final OperationLogRecorder operationLog;

    private final SysCustomFieldDefRepository sysCustomFieldDefRepository;
    private final SysDictRepository sysDictRepository;
    private final SysRoleFieldRuleRepository sysRoleFieldRuleRepository;
    private final SysRoleRepository sysRoleRepository;

    private final SysCustomFieldDefAssembler sysCustomFieldDefAssembler;

    private final FieldPermissionCatalog fieldPermissionCatalog;

    @Override
    protected SysCustomFieldDefRepository repository() {
        return sysCustomFieldDefRepository;
    }

    @Override
    protected SysCustomFieldDefAssembler assembler() {
        return sysCustomFieldDefAssembler;
    }

    @Override
    public RPage<SysCustomFieldDefVO> page(SysCustomFieldDefQueryDTO queryDTO) {
        WorkspaceContextGuard.assertTenant();
        return sysCustomFieldDefRepository.findPage(queryDTO);
    }

    @Override
    public SysCustomFieldDefVO getById(Long id) {
        WorkspaceContextGuard.assertTenant();
        return sysCustomFieldDefRepository.findVOById(id);
    }

    /**
     * 查询已注册支持自定义字段的业务实体下拉列表，并标明是否支持字段权限开关
     *
     * @return {@link List} 已注册实体编码、名称与字段权限支持标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public List<SysCustomFieldEntityVO> listEntities() {
        WorkspaceContextGuard.assertTenant();
        return customFieldEntityRegistry.listAll().stream()
            .map(provider -> new SysCustomFieldEntityVO(
                provider.entityCode(),
                I18nUtils.getMessage(provider.labelKey()),
                fieldPermissionRegistry.findByCode(provider.entityCode()).isPresent()))
            .toList();
    }

    /**
     * 新增自定义字段定义，默认关闭字段权限管控，并拦截复用仍有历史值的受控字段键
     *
     * @param createDTO 新增请求
     * @return {@link Long} 新建字段定义 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public Long create(SysCustomFieldDefCreateDTO createDTO) {
        // 1. 校验租户工作区、实体已注册、字段权限开关与历史键复用限制
        WorkspaceContextGuard.assertTenant();
        CustomFieldEntityProvider provider = requireRegisteredEntity(createDTO.getEntityCode());
        boolean permissionControlled = BooleanUtils.isTrue(createDTO.getPermissionControlled());
        if (permissionControlled) {
            assertEntitySupportsFieldPermission(provider.entityCode());
            assertFieldRuleSavePermission();
        }
        if (sysCustomFieldDefRepository.existsByEntityCodeAndFieldKey(
            createDTO.getEntityCode(), createDTO.getFieldKey())) {
            throw BizException.i18n("system.custom-field.field-key.duplicate", createDTO.getFieldKey());
        }
        if (provider.hasStoredFieldValue(createDTO.getFieldKey())) {
            throw BizException.i18n("system.custom-field.field-key.historical-data-exists", createDTO.getFieldKey());
        }

        // 2. 校验并整理选项或字典编码，新增字段默认启用
        SysCustomFieldDef entity = toCreateEntity(createDTO);
        entity.setPermissionControlled(permissionControlled);
        applyTypeConfig(entity, createDTO.getFieldType(), createDTO.getDictCode(), createDTO.getOptions());
        entity.setStatus(CommonStatus.ENABLED.getCode());

        // 3. 保存字段定义并清理当前请求缓存，同时创建同名字段时提示字段键重复
        try {
            sysCustomFieldDefRepository.save(entity);
        } catch (DuplicateKeyException exception) {
            throw BizException.i18n("system.custom-field.field-key.duplicate", createDTO.getFieldKey());
        }
        fieldPermissionCatalog.clearRequestCache();
        operationLog.create(entity.getId(), operationBizNo(entity))
            .record("system.operation.custom-field.create");
        return entity.getId();
    }

    /**
     * 更新自定义字段定义，实体编码与字段键创建后不可修改；关闭字段权限前核验无显式角色规则引用
     *
     * @param updateDTO 更新请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void update(SysCustomFieldDefUpdateDTO updateDTO) {
        // 1. 读取既有定义并核对版本号
        WorkspaceContextGuard.assertTenant();
        SysCustomFieldDef existing = sysCustomFieldDefRepository.findById(updateDTO.getId());
        if (Objects.isNull(existing)) {
            throw BizException.i18n("common.row.not-accessible");
        }
        VersionChecks.assertMatches(existing.getVersion(), updateDTO.getVersion());

        // 2. 变更字段权限开关时检查权限与角色引用，避免绕过限制突然放开历史敏感值
        boolean currentControlled = BooleanUtils.isTrue(existing.getPermissionControlled());
        boolean nextControlled = Objects.requireNonNullElse(updateDTO.getPermissionControlled(), currentControlled);
        if (nextControlled != currentControlled) {
            if (nextControlled) {
                assertEntitySupportsFieldPermission(existing.getEntityCode());
            }
            assertFieldRuleSavePermission();
            if (!nextControlled) {
                assertNoExplicitRoleRules(List.of(existing));
            }
        }

        // 3. 保留不可变字段与原状态，按版本更新并清理请求缓存
        SysCustomFieldDef patch = toUpdateEntity(updateDTO);
        patch.setEntityCode(existing.getEntityCode());
        patch.setFieldKey(existing.getFieldKey());
        patch.setPermissionControlled(nextControlled);
        applyTypeConfig(patch, updateDTO.getFieldType(), updateDTO.getDictCode(), updateDTO.getOptions());

        VersionChecks.assertUpdated(sysCustomFieldDefRepository.update(patch));
        fieldPermissionCatalog.clearRequestCache();
        operationLog.update(existing.getId(), operationBizNo(existing))
            .record("system.operation.custom-field.update");
    }

    /**
     * 按预期版本切换自定义字段启用或停用状态；状态未变时仍校验版本号，不递增版本
     *
     * @param id        字段定义 ID
     * @param statusDTO 目标状态与预期版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void updateStatus(Long id, SysCustomFieldDefStatusDTO statusDTO) {
        WorkspaceContextGuard.assertTenant();
        assertValidStatus(statusDTO.status());
        SysCustomFieldDef existing = sysCustomFieldDefRepository.findById(id);
        if (Objects.isNull(existing)) {
            throw BizException.i18n("common.row.not-accessible");
        }
        int expectedVersion = VersionChecks.assertMatches(existing.getVersion(), statusDTO.version());
        if (BooleanUtils.isTrue(existing.getPermissionControlled())) {
            assertFieldRuleSavePermission();
        }
        if (Objects.equals(existing.getStatus(), statusDTO.status())) {
            return;
        }
        VersionChecks.assertUpdated(
            sysCustomFieldDefRepository.updateStatusByVersion(id, statusDTO.status(), expectedVersion));
        fieldPermissionCatalog.clearRequestCache();
        operationLog.update(id, operationBizNo(existing))
            .record("system.operation.custom-field.status");
    }

    /**
     * 禁止跳过版本校验执行无版本批量删除，调用方须改用 {@link #removeWithVersions(List)}
     *
     * @param ids 字段定义 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void remove(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return;
        }
        throw BizException.i18n(ResultCode.BAD_REQUEST, "common.version.required");
    }

    /**
     * 按 ID 与预期版本批量逻辑删除自定义字段定义；任一版本过期、无权限或仍被角色规则引用时整批回滚
     *
     * @param items 待删除字段定义的 ID 与版本列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void removeWithVersions(List<IdVersionDTO> items) {
        WorkspaceContextGuard.assertTenant();
        if (ObjectUtils.isEmpty(items)) {
            return;
        }

        // 1. 按 ID 升序写入，拒绝重复 ID
        List<IdVersionDTO> sortedItems = items.stream()
            .sorted(Comparator.comparing(IdVersionDTO::id))
            .toList();
        List<Long> sortedIds = sortedItems.stream().map(IdVersionDTO::id).toList();
        if (CollectionUtils.toUniqueSet(sortedIds).size() != sortedIds.size()) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "common.id.duplicate");
        }

        // 2. 核对整批定义的版本与权限，停用字段也要检查角色引用
        List<SysCustomFieldDef> defs = sysCustomFieldDefRepository.findByIds(sortedIds);
        if (defs.size() != sortedIds.size()) {
            throw BizException.i18n("common.row.not-accessible");
        }
        Map<Long, SysCustomFieldDef> byId = Maps.uniqueIndex(defs, SysCustomFieldDef::getId);
        for (IdVersionDTO item : sortedItems) {
            VersionChecks.assertMatchedIdAndVersion(byId.get(item.id()), item.id(), item.version());
        }
        if (defs.stream().anyMatch(def -> BooleanUtils.isTrue(def.getPermissionControlled()))) {
            assertFieldRuleSavePermission();
        }
        List<SysCustomFieldDef> sortedDefs = sortedIds.stream().map(byId::get).toList();
        assertNoExplicitRoleRules(sortedDefs);

        // 3. 按升序逐项条件删除，任一项命中 0 行立即抛冲突回滚整批
        for (IdVersionDTO item : sortedItems) {
            VersionChecks.assertUpdated(
                sysCustomFieldDefRepository.removeByIdAndVersion(item.id(), item.version()));
        }
        fieldPermissionCatalog.clearRequestCache();
        for (SysCustomFieldDef def : sortedDefs) {
            operationLog.delete(def.getId(), operationBizNo(def))
                .record("system.operation.custom-field.remove");
        }
    }

    /**
     * 确认目标实体编码已在注册表登记并返回对应提供者
     *
     * @param entityCode 业务实体编码
     * @return {@link CustomFieldEntityProvider} 已登记实体提供者
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private CustomFieldEntityProvider requireRegisteredEntity(String entityCode) {
        return customFieldEntityRegistry.findByEntityCode(entityCode)
            .orElseThrow(() -> BizException.i18n("system.custom-field.entity.invalid"));
    }

    /**
     * 确认目标业务实体已接入字段权限资源，未接入实体禁止开启字段权限开关
     *
     * @param entityCode 业务实体编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private void assertEntitySupportsFieldPermission(String entityCode) {
        if (fieldPermissionRegistry.findByCode(entityCode).isEmpty()) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "system.custom-field.permission-controlled.unsupported");
        }
    }

    /**
     * 变更字段权限开关或删除受控定义时，校验操作者同时具备角色字段授权权限
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static void assertFieldRuleSavePermission() {
        if (!StpUtil.hasPermission(FIELD_RULE_SAVE_PERMISSION)) {
            throw BizException.i18n(ResultCode.API_PERMISSION_DENIED,
                "system.custom-field.permission-controlled.forbidden");
        }
    }

    /**
     * 一次查出全部角色引用，按传入顺序提示第一个仍在使用的字段和关联角色
     *
     * @param defs 待删除或关闭字段权限的定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private void assertNoExplicitRoleRules(List<SysCustomFieldDef> defs) {
        String prefix = FieldPermissionAuthorizer.CUSTOM_FIELD_PREFIX;
        Map<String, Set<String>> keysByResource = defs.stream().collect(Collectors.groupingBy(
            SysCustomFieldDef::getEntityCode, Collectors.mapping(def -> prefix + def.getFieldKey(), Collectors.toSet())));
        List<SysRoleFieldRule> rules = sysRoleFieldRuleRepository.findByResourceFields(keysByResource);
        if (rules.isEmpty()) {
            return;
        }
        var byField = Multimaps.index(rules, rule -> Map.entry(rule.getResourceCode(), rule.getFieldKey()));
        for (SysCustomFieldDef def : defs) {
            var references = byField.get(Map.entry(def.getEntityCode(), prefix + def.getFieldKey()));
            if (references.isEmpty()) {
                continue;
            }
            List<Long> roleIds = references.stream().map(SysRoleFieldRule::getRoleId).distinct().sorted().toList();
            String roleNames = sysRoleRepository.findByIds(roleIds).stream()
                .map(SysRole::getName)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.joining(", "));
            if (StringUtils.isBlank(roleNames)) {
                roleNames = roleIds.stream().map(String::valueOf).collect(Collectors.joining(", "));
            }
            throw BizException.i18n(ResultCode.BAD_REQUEST,
                "system.custom-field.permission-rules.in-use", def.getLabel(), roleNames);
        }
    }

    /**
     * 按字段类型校验并清理 dictCode 与 options，避免切换类型后残留无关配置
     *
     * @param target    待写入实体
     * @param fieldType 字段类型
     * @param dictCode  字典编码
     * @param options   静态选项列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private void applyTypeConfig(SysCustomFieldDef target, CustomFieldType fieldType, String dictCode,
                                 List<String> options) {
        if (Objects.isNull(fieldType)) {
            throw BizException.i18n("system.custom-field.type.invalid");
        }
        if (fieldType == CustomFieldType.DICT) {
            String trimmedDictCode = StringUtils.trimToNull(dictCode);
            SysDict dict = trimmedDictCode == null ? null : sysDictRepository.findByCode(trimmedDictCode);
            if (dict == null || !CommonStatus.ENABLED.matches(dict.getStatus())) {
                throw BizException.i18n("system.custom-field.dict.invalid");
            }
            target.setDictCode(trimmedDictCode);
            target.setOptions(null);
            return;
        }
        if (fieldType == CustomFieldType.SELECT) {
            List<String> normalizedOptions = normalizeOptions(options);
            if (normalizedOptions.isEmpty()) {
                throw BizException.i18n("system.custom-field.options.required");
            }
            target.setDictCode(null);
            target.setOptions(normalizedOptions);
            return;
        }
        target.setDictCode(null);
        target.setOptions(null);
    }

    /**
     * 清洗静态选项列表，拒绝包含空白项并保持顺序去重
     *
     * @param options 原始选项列表
     * @return {@link List} 去重后的非空选项列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static List<String> normalizeOptions(List<String> options) {
        if (ObjectUtils.isEmpty(options)) {
            return List.of();
        }
        if (options.stream().anyMatch(StringUtils::isBlank)) {
            throw BizException.i18n("system.custom-field.options.required");
        }
        return options.stream()
            .map(String::trim)
            .distinct()
            .toList();
    }

    /**
     * 校验启停状态值合法
     *
     * @param status 状态值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static void assertValidStatus(Integer status) {
        if (CommonStatus.isInvalid(status)) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "common.status.invalid");
        }
    }

    /**
     * 组装操作日志使用的业务标识，形如「实体编码.字段键」
     *
     * @param def 自定义字段定义
     * @return {@link String} 业务标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static String operationBizNo(SysCustomFieldDef def) {
        return String.join(Chars.DOT, def.getEntityCode(), def.getFieldKey());
    }
}
