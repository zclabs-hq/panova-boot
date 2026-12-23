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
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.BasicFilterValidator;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.FilterViewType;
import cn.zclabs.panova.common.filter.TableSort;
import cn.zclabs.panova.common.util.CollectionUtils;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterCompiler.Session;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.application.assembler.SysUserTableViewAssembler;
import cn.zclabs.panova.modules.system.application.dto.user.view.SysUserTableViewConfigDTO;
import cn.zclabs.panova.modules.system.application.dto.user.view.SysUserTableViewCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.user.view.SysUserTableViewUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserTableViewVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUserTableView;
import cn.zclabs.panova.modules.system.domain.repository.SysUserTableViewRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.UserTableViewCache;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * 保存和恢复当前用户的高级筛选视图
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-21
 */
@Service
@RequiredArgsConstructor
public class SysUserTableViewService {

    /**
     * 单个视图配置允许的最大字符数
     */
    private static final int MAX_CONFIG_LENGTH = 64 * 1024;

    private final SysUserTableViewRepository sysUserTableViewRepository;

    private final SysUserTableViewAssembler sysUserTableViewAssembler;

    private final SysSettingValueService sysSettingValueService;
    private final SysTableFilterFieldService sysTableFilterFieldService;

    private final FieldPermissionAuthorizer fieldPermissionAuthorizer;
    private final FieldPermissionRegistry fieldPermissionRegistry;

    private final TableFilterCompiler tableFilterCompiler;
    private final UserTableViewCache userTableViewCache;

    /**
     * 用当前页面已经核验的字段检查全部个人视图
     *
     * @param fields 表格初始化时读取的字段
     * @return {@link List} 当前工作区的个人视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    List<SysUserTableViewVO> list(SysTableFilterFieldService.RuntimeFields fields) {
        String tableKey = fields.table().tableKey();
        UserTableViewOwner scope = currentScope();

        // 缓存键包含用户、租户和表格，平台与租户工作区不会共享视图
        List<SysUserTableView> views = userTableViewCache.get(scope.userId(), scope.tenantId(), tableKey,
            () -> List.copyOf(sysUserTableViewRepository.findAll(scope.userId(), scope.tenantId(), tableKey)));

        // 已完成页面权限检查；没有个人视图时无需打开编译会话
        if (views.isEmpty()) {
            return List.of();
        }

        // 整批视图共用这一次读到的字段配置与隐藏字段集，兼容性判断不会在循环里反复查库
        Session compilation = tableFilterCompiler.openViewSession(fields.table(),
            sysTableFilterFieldService.compilableFields(fields));
        Predicate<String> restricted = restrictedFields(compilation, fields.hiddenKeys());
        return views.stream().map(view -> toVO(view, compilation, restricted)).toList();
    }

    /**
     * 新建视图，并按需把它设为当前访问范围的默认视图
     *
     * @param createDTO 表格标识与视图内容
     * @return {@link Long} 新视图 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    @BizTransactional
    public Long create(SysUserTableViewCreateDTO createDTO) {
        // 1. 校验页面权限、范围、数量上限和视图名
        String tableKey = StringUtils.trim(createDTO.tableKey());
        sysTableFilterFieldService.assertPageAccess(tableKey);
        UserTableViewOwner scope = currentScope();
        String name = normalizeName(createDTO.name());
        int maxViewsPerTable = maxViewsPerTable();
        if (sysUserTableViewRepository.count(scope.userId(), scope.tenantId(), tableKey) >= maxViewsPerTable) {
            throw BizException.i18n("system.table-view.max-exceeded", maxViewsPerTable);
        }
        ensureUniqueName(scope, tableKey, name, null);

        // 2. 编译并序列化视图配置后再写入数据库
        String configJson = serializeValidated(tableKey, createDTO.viewType(), createDTO.viewConfig());

        SysUserTableView entity = SysUserTableView.builder()
            .userId(scope.userId())
            .tenantId(scope.tenantId())
            .tableKey(tableKey)
            .name(name)
            .viewType(createDTO.viewType().name())
            .viewConfig(configJson)
            .defaultFlag(FlagUtils.toValue(false))
            .sort(ObjectUtils.getIfNull(createDTO.sort(), 0))
            .build();

        // 唯一索引处理并发同名写入，应用层提示用户刷新后再试
        try {
            sysUserTableViewRepository.save(entity);
        } catch (DuplicateKeyException exception) {
            throw BizException.i18n("system.table-view.name.duplicate.refresh");
        }

        // 3. 需要默认视图时在同一事务内替换，避免新视图已保存但默认状态未更新
        if (FlagUtils.isTrue(createDTO.defaultFlag())) {
            try {
                replaceDefault(scope, entity);
            } catch (DuplicateKeyException exception) {
                throw BizException.i18n(ResultCode.CONCURRENT_UPDATE, "system.table-view.default.concurrent-update");
            }
        }

        // 4. 提交后再清当前表格的已保存筛选缓存
        evictAfterCommit(scope, tableKey);
        return entity.getId();
    }

    /**
     * 更新视图名称、已应用快照和排序
     *
     * @param id        视图 ID
     * @param updateDTO 视图内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    @BizTransactional
    public void update(Long id, SysUserTableViewUpdateDTO updateDTO) {
        // 1. 按用户和租户读取视图，再校验页面权限及名称唯一性
        UserTableViewOwner scope = currentScope();
        SysUserTableView entity = requireScoped(id, scope);
        sysTableFilterFieldService.assertPageAccess(entity.getTableKey());
        String name = normalizeName(updateDTO.name());
        ensureUniqueName(scope, entity.getTableKey(), name, id);

        // 2. 编译校验视图配置，保留客户端版本供仓储检查并发修改
        entity.setName(name);
        entity.setViewType(updateDTO.viewType().name());
        entity.setViewConfig(serializeValidated(entity.getTableKey(), updateDTO.viewType(), updateDTO.viewConfig()));
        entity.setSort(ObjectUtils.getIfNull(updateDTO.sort(), 0));
        entity.setVersion(VersionChecks.assertMatches(entity.getVersion(), updateDTO.version()));

        // 3. 按版本保存，版本冲突或并发同名时拒绝，成功后在提交时清除缓存
        try {
            VersionChecks.assertUpdated(sysUserTableViewRepository.update(entity));
        } catch (DuplicateKeyException exception) {
            throw BizException.i18n("system.table-view.name.duplicate.rename");
        }
        evictAfterCommit(scope, entity.getTableKey());
    }

    /**
     * 删除当前访问范围内的指定视图
     *
     * @param id      视图 ID
     * @param version 乐观锁版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    @BizTransactional
    public void remove(Long id, Integer version) {
        UserTableViewOwner scope = currentScope();
        SysUserTableView entity = requireScoped(id, scope);
        sysTableFilterFieldService.assertPageAccess(entity.getTableKey());
        int expectedVersion = VersionChecks.assertMatches(entity.getVersion(), version);

        // 删除条件重复带上访问范围与版本号，避免查完以后视图归属或内容发生变化
        VersionChecks.assertUpdated(sysUserTableViewRepository.remove(
            id, scope.userId(), scope.tenantId(), entity.getTableKey(), expectedVersion));

        evictAfterCommit(scope, entity.getTableKey());
    }

    /**
     * 用指定视图替换当前表格的默认视图；已是默认视图时不递增版本
     *
     * @param id 视图 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void setDefault(Long id) {
        UserTableViewOwner scope = currentScope();
        SysUserTableView entity = requireScoped(id, scope);
        sysTableFilterFieldService.assertPageAccess(entity.getTableKey());
        if (FlagUtils.isTrue(entity.getDefaultFlag())) {
            return;
        }

        // 清旧默认和设新默认必须在同一事务内完成
        try {
            replaceDefault(scope, entity);
        } catch (DuplicateKeyException exception) {
            throw BizException.i18n(ResultCode.CONCURRENT_UPDATE, "system.table-view.default.concurrent-update");
        }

        evictAfterCommit(scope, entity.getTableKey());
    }

    /**
     * 清除原默认视图并设置新的默认视图
     *
     * @param scope  当前访问范围
     * @param entity 新的默认视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    private void replaceDefault(UserTableViewOwner scope, SysUserTableView entity) {
        sysUserTableViewRepository.clearDefault(scope.userId(), scope.tenantId(), entity.getTableKey());

        // setDefault 再次带上访问范围，并拒绝并发删除或并发切换造成的空更新
        if (!sysUserTableViewRepository.setDefault(entity.getId(), scope.userId(), scope.tenantId(),
            entity.getTableKey())) {
            throw BizException.i18n(ResultCode.CONCURRENT_UPDATE, "system.table-view.default.concurrent-update");
        }
    }

    /**
     * 查询并校验当前用户可访问的视图
     *
     * @param id    视图 ID
     * @param scope 当前访问范围
     * @return {@link SysUserTableView} 用户表格视图实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    private SysUserTableView requireScoped(Long id, UserTableViewOwner scope) {
        return Optional.ofNullable(sysUserTableViewRepository.findById(id, scope.userId(), scope.tenantId()))
            .orElseThrow(() -> BizException.i18n("system.table-view.scope.not-found"));
    }

    /**
     * 校验同一表格下的视图名称是否唯一
     *
     * @param scope      当前访问范围
     * @param tableKey   表格标识
     * @param name       视图名称
     * @param excludedId 更新时排除的视图 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    private void ensureUniqueName(UserTableViewOwner scope, String tableKey, String name, Long excludedId) {
        if (sysUserTableViewRepository.existsName(scope.userId(), scope.tenantId(), tableKey, name, excludedId)) {
            throw BizException.i18n("system.table-view.name.duplicate");
        }
    }

    /**
     * 校验视图配置并序列化为 JSON
     *
     * @param tableKey 表格标识
     * @param viewType 视图类型
     * @param config   视图配置
     * @return {@link String} 视图配置 JSON
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    private String serializeValidated(String tableKey, FilterViewType viewType, SysUserTableViewConfigDTO config) {
        // 先补齐默认值再校验，写入库的是整理后的内容，不保留请求里缺字段的不完整结构
        Session compilation = tableFilterCompiler.openSession(tableKey);
        Set<String> hidden = fieldPermissionRegistry.findByTableKey(tableKey)
            .map(fieldPermissionAuthorizer::hiddenFieldKeys)
            .orElse(Set.of());
        if (containsRestrictedField(config, restrictedFields(compilation, hidden))) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "system.table-view.hidden-field.incompatible");
        }
        SysUserTableViewConfigDTO normalized = validateConfig(config, viewType, compilation);
        String json = JsonUtils.toJson(normalized);

        if (StringUtils.isBlank(json)) {
            throw BizException.i18n("system.table-view.content.serialize-failed");
        }
        if (StringUtils.length(json) > MAX_CONFIG_LENGTH) {
            throw BizException.i18n("system.table-view.content.too-large");
        }
        return json;
    }

    /**
     * 用同一次读到的字段配置，校验筛选表达式和排序
     *
     * @param config      视图配置
     * @param viewType    视图类型
     * @param compilation 单次请求编译会话
     * @return {@link SysUserTableViewConfigDTO} 补齐默认值后的视图配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    private SysUserTableViewConfigDTO validateConfig(SysUserTableViewConfigDTO config, FilterViewType viewType, Session compilation) {
        // 1. 配置与类型必填，未指定逻辑运算符时使用 AND
        SysUserTableViewConfigDTO validConfig = Optional.ofNullable(config)
            .orElseThrow(() -> BizException.i18n("system.table-view.content.required"));
        FilterViewType validViewType = Optional.ofNullable(viewType)
            .orElseThrow(() -> BizException.i18n("system.table-view.type.required"));
        FilterExpression.Group filter = ObjectUtils.getIfNull(validConfig.filter(), new FilterExpression.Group());
        if (filter.getLogic() == null) {
            filter.setLogic(FilterExpression.Logic.AND);
        }

        // 2. 基础视图只允许根 AND 扁平规则
        if (validViewType == FilterViewType.BASIC) {
            assertBasicFilter(filter);
        } else if (ObjectUtils.isNotEmpty(validConfig.visibleFieldKeys())) {
            throw BizException.i18n("system.table-view.advanced.basic-layout-forbidden");
        }

        // 3. 基础栏只能保存当前表格开放的字段
        if (validViewType == FilterViewType.BASIC && ObjectUtils.isNotEmpty(validConfig.visibleFieldKeys())) {
            for (String fieldKey : validConfig.visibleFieldKeys()) {
                if (!compilation.hasField(fieldKey)) {
                    throw BizException.i18n(ResultCode.BAD_REQUEST, "system.table-filter.field.invalid");
                }
            }
        }

        // 4. 用同一次字段配置校验筛选和排序
        compilation.validatePersistedFilter(filter);
        compilation.compileSorting(ObjectUtils.getIfNull(validConfig.sorting(), List.of()));

        List<String> visibleFieldKeys = validViewType == FilterViewType.BASIC
            ? CollectionUtils.copyList(validConfig.visibleFieldKeys())
            : List.of();
        return SysUserTableViewConfigDTO.builder()
            .visibleFieldKeys(visibleFieldKeys)
            .filter(filter)
            .sorting(CollectionUtils.copyList(validConfig.sorting()))
            .build();
    }

    /**
     * 基础视图只允许扁平 AND 规则，不能包含嵌套分组
     *
     * @param filter 筛选表达式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    private static void assertBasicFilter(FilterExpression.Group filter) {
        switch (BasicFilterValidator.check(filter)) {
            case ROOT_NOT_AND -> throw BizException.i18n("system.table-view.basic.match-all-only");
            case NESTED_GROUP -> throw BizException.i18n("system.table-view.basic.group-forbidden");
            case NONE -> {
            }
        }
    }

    /**
     * 把领域实体转换为视图结果并标记兼容状态
     * <p>
     * 若视图引用了当前查看人不可见的字段，先剔除 {@code viewConfig} 并返回安全提示，数据库原记录保持不变
     *
     * @param entity      用户表格视图实体
     * @param compilation 单次请求编译会话
     * @param restricted  判断字段是否已不可见
     * @return {@link SysUserTableViewVO} 用户表格视图结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    private SysUserTableViewVO toVO(SysUserTableView entity, Session compilation, Predicate<String> restricted) {
        FilterViewType viewType = parseViewType(entity.getViewType());
        SysUserTableViewConfigDTO config;
        try {
            config = parseConfig(entity.getViewConfig());
        } catch (BizException exception) {
            return sysUserTableViewAssembler.toVO(entity, viewType, null, false,
                I18nUtils.getMessage(exception));
        }

        if (containsRestrictedField(config, restricted)) {
            return sysUserTableViewAssembler.toVO(entity, viewType, null, false,
                I18nUtils.getMessage("system.table-view.hidden-field.incompatible"));
        }

        // 当前视图的协议或字段不匹配，只把它标成不兼容，数据库和缓存故障仍往上抛
        try {
            validateConfig(config, viewType, compilation);
            return sysUserTableViewAssembler.toVO(entity, viewType, config, true, null);
        } catch (BizException exception) {
            return sysUserTableViewAssembler.toVO(entity, viewType, config, false,
                I18nUtils.getMessage(exception));
        }
    }

    /**
     * 停用和删除的自定义字段已不在权限分组中，旧视图仍可能含有这些字段的筛选值
     *
     * @param compilation 当前表格的筛选配置
     * @param hidden      当前用户不可见的字段键
     * @return {@link Predicate} 命中时不返回视图内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static Predicate<String> restrictedFields(Session compilation, Set<String> hidden) {
        return key -> key != null && (hidden.contains(key)
            || key.startsWith(TableFilterCompiler.CUSTOM_FIELD_PREFIX) && !compilation.hasField(key));
    }

    /**
     * 同时检查基础栏、排序和嵌套条件，避免从旧视图还原受限字段
     *
     * @param config     视图配置
     * @param restricted 当前不可见的字段
     * @return {@code boolean} 是否引用受限字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static boolean containsRestrictedField(SysUserTableViewConfigDTO config, Predicate<String> restricted) {
        if (config == null) {
            return false;
        }
        return ObjectUtils.isNotEmpty(config.visibleFieldKeys()) && config.visibleFieldKeys().stream().anyMatch(restricted)
            || ObjectUtils.isNotEmpty(config.sorting()) && config.sorting().stream()
            .filter(Objects::nonNull).map(TableSort::fieldKey).anyMatch(restricted)
            || containsRestrictedRule(config.filter(), restricted);
    }

    /**
     * 检查筛选树的每一层条件
     *
     * @param node       当前节点
     * @param restricted 当前不可见的字段
     * @return {@code boolean} 是否含受限条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static boolean containsRestrictedRule(FilterExpression node, Predicate<String> restricted) {
        if (node instanceof FilterExpression.Rule rule) {
            return restricted.test(rule.getFieldKey());
        }
        return node instanceof FilterExpression.Group group && ObjectUtils.isNotEmpty(group.getChildren())
            && group.getChildren().stream().anyMatch(child -> containsRestrictedRule(child, restricted));
    }

    /**
     * 解析视图类型；无法识别的值标记为不兼容
     *
     * @param viewType 数据库中的视图类型
     * @return {@link FilterViewType} 视图类型，无法识别时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    private static FilterViewType parseViewType(String viewType) {
        try {
            return Optional.ofNullable(viewType).map(FilterViewType::valueOf).orElse(null);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    /**
     * 解析视图配置 JSON
     *
     * @param json 视图配置 JSON
     * @return {@link SysUserTableViewConfigDTO} 视图配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    private static SysUserTableViewConfigDTO parseConfig(String json) {
        return Optional.ofNullable(JsonUtils.fromJson(json, SysUserTableViewConfigDTO.class))
            .orElseThrow(() -> BizException.i18n("system.table-view.content.parse-failed"));
    }

    /**
     * 去除视图名称首尾空白并校验必填项
     *
     * @param name 原始视图名称
     * @return {@link String} 去掉首尾空白后的视图名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    private static String normalizeName(String name) {
        String normalized = StringUtils.trim(name);
        if (StringUtils.isBlank(normalized)) {
            throw BizException.i18n("system.table-view.name.required");
        }
        return normalized;
    }

    /**
     * 读取当前用户和租户访问范围
     *
     * @return {@link UserTableViewOwner} 当前访问范围
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    private static UserTableViewOwner currentScope() {
        return new UserTableViewOwner(UserContextHolder.userId(), UserContextHolder.tenantId());
    }

    /**
     * 当前平台允许一张表存多少个视图
     *
     * @return {@code int} 单个用户在同一访问范围和表格下允许保存的视图数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    private int maxViewsPerTable() {
        return sysSettingValueService.getPlatformTableFilterSetting().maxViewsPerTable();
    }

    /**
     * 事务提交后清除当前用户在指定表格的已保存筛选缓存
     *
     * @param scope    当前访问范围
     * @param tableKey 表格标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    private void evictAfterCommit(UserTableViewOwner scope, String tableKey) {
        userTableViewCache.evictAfterCommit(scope.userId(), scope.tenantId(), tableKey);
    }

    /**
     * 当前用户表格视图的访问范围
     *
     * @param userId   用户 ID
     * @param tenantId 租户 ID，平台后台为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-21
     */
    private record UserTableViewOwner(Long userId, Long tenantId) {
    }
}
