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

package cn.zclabs.panova.modules.system.infrastructure.fieldpermission;

import cn.zclabs.panova.common.context.ScopedThreadLocal;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.web.HttpRequestUtils;
import cn.zclabs.panova.modules.system.domain.entity.SysCustomFieldDef;
import cn.zclabs.panova.modules.system.domain.repository.SysCustomFieldDefRepository;
import cn.zclabs.panova.modules.system.infrastructure.customfield.CustomFieldEntityRegistry;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * 合并静态字段权限目录与当前租户已启用受控自定义字段，在同一 HTTP 请求内复用定义查询
 * <p>
 * 平台工作区不加载租户定义，租户动态字段也不会写入全局静态注册表；
 * 授权写入和定义变更前需直接查询数据库时使用无缓存方法
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Component
@RequiredArgsConstructor
public class FieldPermissionCatalog {

    /**
     * 当前 HTTP 请求复用启用自定义字段定义的属性名
     */
    private static final String CUSTOM_DEFS_REQUEST_CACHE = FieldPermissionCatalog.class.getName() + ".CUSTOM_DEFS";

    /**
     * 当前 HTTP 请求复用生效字段权限映射的属性名（供写后失效）
     */
    static final String LEVELS_REQUEST_CACHE = RoleBasedFieldPermissionAuthorizer.class.getName() + ".LEVELS";

    /**
     * 后台批次没有 HTTP 请求，字段定义只在本批次有效
     */
    private final ScopedThreadLocal<Map<EntityKey, List<SysCustomFieldDef>>> batchDefinitions = new ScopedThreadLocal<>();

    private final FieldPermissionRegistry fieldPermissionRegistry;
    private final CustomFieldEntityRegistry customFieldEntityRegistry;

    private final SysCustomFieldDefRepository sysCustomFieldDefRepository;

    /**
     * 与本批次的角色规则共用生命周期，结束或异常时释放字段定义
     *
     * @param action 本批次操作
     * @param <T>    返回类型
     * @return {@code T} 批次结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    <T> T withBatchDefinitions(Supplier<T> action) {
        return batchDefinitions.callWith(new HashMap<>(), action);
    }

    /**
     * 查询当前租户指定实体下已启用的自定义字段定义（同一 HTTP 请求内按租户与实体复用）
     *
     * @param entityCode 业务实体编码
     * @return {@link List} 已启用的自定义字段定义，平台工作区或未注册实体返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public List<SysCustomFieldDef> listEnabledCustomDefs(String entityCode) {
        if (!isTenantWorkspace() || StringUtils.isBlank(entityCode)
            || !customFieldEntityRegistry.existsEntityCode(entityCode)) {
            return List.of();
        }
        Long tenantId = UserContextHolder.tenantId();
        Map<EntityKey, List<SysCustomFieldDef>> cache = batchDefinitions.isPresent() ? batchDefinitions.peek()
            : HttpRequestUtils.requestScopedMap(CUSTOM_DEFS_REQUEST_CACHE);
        return cache.computeIfAbsent(new EntityKey(tenantId, entityCode),
            _ -> List.copyOf(sysCustomFieldDefRepository.findEnabledByEntityCode(entityCode)));
    }

    /**
     * 按字段权限资源编码读取关联实体已启用的自定义字段定义（先匹配资源编码，再回退表格标识）
     *
     * @param resourceCode 字段权限资源编码
     * @return {@link List} 已启用的自定义字段定义列表，非租户工作区或未关联实体时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public List<SysCustomFieldDef> listEnabledCustomDefsForResource(String resourceCode) {
        if (!isTenantWorkspace() || StringUtils.isBlank(resourceCode)) {
            return List.of();
        }
        return fieldPermissionRegistry.findByCode(resourceCode)
            .map(this::findEntityCode)
            .map(this::listEnabledCustomDefs)
            .orElse(List.of());
    }

    /**
     * 计算指定资源的有效受控字段清单（固定字段 + 当前租户已启用受控自定义字段）
     *
     * @param resourceCode 资源编码
     * @return {@link Optional} 合并后的资源元数据；静态资源未登记时返回空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public Optional<EffectiveResource> findEffectiveResource(String resourceCode) {
        return fieldPermissionRegistry.findByCode(resourceCode).map(resource ->
            buildEffectiveResource(resource, listEnabledCustomDefs(findEntityCode(resource))));
    }

    /**
     * 直接查询数据库构建全部可授权资源清单（固定字段 + 当前租户已启用受控自定义字段）
     * <p>
     * 供角色授权读取和 {@code SERIALIZABLE} 事务内校验目录版本快照使用，不读写请求缓存
     *
     * @return {@link List} 按资源编码升序排列的有效资源列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public List<EffectiveResource> loadEffectiveResourcesDirect() {
        List<FieldPermissionRegistry.ResourceMetadata> staticResources = fieldPermissionRegistry.list();
        if (staticResources.isEmpty()) {
            return List.of();
        }
        if (!isTenantWorkspace()) {
            return staticResources.stream()
                .map(resource -> buildEffectiveResource(resource, List.of()))
                .toList();
        }
        // 1. 批量收集已接入自定义字段实体的资源映射，避免循环查库
        Map<String, String> entityByResource = new LinkedHashMap<>();
        for (FieldPermissionRegistry.ResourceMetadata resource : staticResources) {
            Optional.ofNullable(findEntityCode(resource))
                .ifPresent(entityCode -> entityByResource.put(resource.resourceCode(), entityCode));
        }
        // 2. 一次查询全部已启用受控定义，并按资源编码合并静态字段与动态字段
        Map<String, List<SysCustomFieldDef>> controlledByEntity = entityByResource.isEmpty()
            ? Map.of()
            : sysCustomFieldDefRepository.findControlledEnabledByEntityCodes(entityByResource.values()).stream()
            .collect(Collectors.groupingBy(SysCustomFieldDef::getEntityCode, LinkedHashMap::new, Collectors.toList()));
        return staticResources.stream()
            .map(resource -> {
                String entityCode = entityByResource.get(resource.resourceCode());
                List<SysCustomFieldDef> defs = Objects.isNull(entityCode)
                    ? List.of()
                    : controlledByEntity.getOrDefault(entityCode, List.of());
                return buildEffectiveResource(resource, defs);
            })
            .toList();
    }

    /**
     * 清理当前 HTTP 请求内的自定义字段定义与字段权限缓存，避免同一请求写后读到旧快照
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public void clearRequestCache() {
        HttpRequestUtils.requestScopedMap(CUSTOM_DEFS_REQUEST_CACHE).clear();
        HttpRequestUtils.requestScopedMap(LEVELS_REQUEST_CACHE).clear();
    }

    /**
     * 判断当前上下文是否为有效的租户工作区会话
     *
     * @return {@code boolean} 租户工作区且存在租户 ID 时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public static boolean isTenantWorkspace() {
        return UserContextHolder.isPresent()
            && Optional.ofNullable(UserContextHolder.peekSession())
            .filter(UserContext.Session::isTenant)
            .map(UserContext.Session::tenantId)
            .isPresent();
    }

    /**
     * 定位资源对应的自定义字段实体编码（优先直接匹配，其次通过 {@code tableKey} 匹配）
     *
     * @param resource 静态字段权限资源
     * @return {@link String} 实体编码，未登记时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private String findEntityCode(FieldPermissionRegistry.ResourceMetadata resource) {
        if (customFieldEntityRegistry.existsEntityCode(resource.resourceCode())) {
            return resource.resourceCode();
        }
        if (StringUtils.isBlank(resource.tableKey())) {
            return null;
        }
        return customFieldEntityRegistry.findByTableKey(resource.tableKey())
            .map(provider -> provider.entityCode())
            .orElse(null);
    }

    /**
     * 合并静态字段与受控动态字段元数据，生成不可变有效资源对象
     *
     * @param resource    静态字段权限资源
     * @param enabledDefs 当前租户已启用的自定义字段列表
     * @return {@link EffectiveResource} 有效资源对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static EffectiveResource buildEffectiveResource(FieldPermissionRegistry.ResourceMetadata resource,
                                                            List<SysCustomFieldDef> enabledDefs) {
        List<SysCustomFieldDef> controlledDefs = enabledDefs.stream()
            .filter(def -> BooleanUtils.isTrue(def.getPermissionControlled()))
            .toList();
        List<FieldPermissionRegistry.FieldMetadata> allFields = new ArrayList<>(
            resource.fields().size() + controlledDefs.size());
        allFields.addAll(resource.fields());
        Map<String, FieldPermissionLevel> defaults = new LinkedHashMap<>();
        for (FieldPermissionRegistry.FieldMetadata field : resource.fields()) {
            defaults.put(field.fieldKey(), field.defaultLevel());
        }
        for (SysCustomFieldDef def : controlledDefs) {
            String permissionKey = FieldPermissionAuthorizer.CUSTOM_FIELD_PREFIX + def.getFieldKey();
            allFields.add(new FieldPermissionRegistry.FieldMetadata(
                permissionKey, def.getLabel(), true, BooleanUtils.isTrue(def.getRequired())));
            defaults.put(permissionKey, FieldPermissionLevel.EDITABLE);
        }
        FieldPermissionRegistry.ResourceMetadata metadata = new FieldPermissionRegistry.ResourceMetadata(
            resource.resourceCode(), resource.labelKey(), resource.tableKey(), allFields);
        return new EffectiveResource(metadata, controlledDefs, Map.copyOf(defaults), List.copyOf(enabledDefs));
    }

    /**
     * 合并静态资源与当前租户受控自定义字段后的只读视图
     *
     * @param metadata      包含固定字段与 {@code ext.*} 动态字段的合并元数据
     * @param customDefs    当前租户已启用且开启字段权限的自定义字段定义列表
     * @param defaultLevels 各受控字段默认权限级别映射
     * @param enabledDefs   本次读取的启用定义，授权管理仅加载其中的受控字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public record EffectiveResource(
        FieldPermissionRegistry.ResourceMetadata metadata,
        List<SysCustomFieldDef> customDefs,
        Map<String, FieldPermissionLevel> defaultLevels,
        List<SysCustomFieldDef> enabledDefs
    ) {

        /**
         * 判断指定键是否为本次有效目录内的可维护受控字段
         *
         * @param fieldKey 字段键
         * @return {@code boolean} 命中固定字段或已启用受控动态字段时返回 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-20
         */
        public boolean containsField(String fieldKey) {
            return defaultLevels.containsKey(fieldKey);
        }

        /**
         * 按自定义字段定义 ID 汇总版本号，用于授权保存时核对完整目录快照
         *
         * @return {@link Map} 定义 ID 到版本号的只读映射
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-20
         */
        public Map<Long, Integer> definitionVersions() {
            Map<Long, Integer> versions = new LinkedHashMap<>();
            for (SysCustomFieldDef def : customDefs) {
                versions.put(def.getId(), VersionChecks.requireVersion(def.getVersion()));
            }
            return versions;
        }
    }

    /**
     * 请求级自定义字段定义缓存键
     *
     * @param tenantId   租户 ID
     * @param entityCode 业务实体编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private record EntityKey(Long tenantId, String entityCode) {
    }
}
