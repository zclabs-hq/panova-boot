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

package cn.zclabs.panova.infrastructure.fieldpermission;

import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Component;
import org.springframework.util.ClassUtils;

import java.lang.reflect.Field;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 启动时扫描标注 {@link FieldPermissionResource} 的响应类，生成不可变的字段级权限元数据目录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Slf4j
@Component
public class FieldPermissionRegistry {

    /**
     * 按资源编码升序排列的只读资源元数据索引
     */
    private final Map<String, ResourceMetadata> byResourceCode;

    /**
     * 按高级筛选表标识索引字段权限资源
     */
    private final Map<String, ResourceMetadata> byTableKey;

    /**
     * 扫描应用自动配置包（启动类所在包）下标注 {@link FieldPermissionResource} 的类
     * 没有登记自动配置包的轻量容器（如单元测试）不扫描，目录为空
     *
     * @param beanFactory Spring 容器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Autowired
    public FieldPermissionRegistry(BeanFactory beanFactory) {
        this(findResourceTypes(AutoConfigurationPackages.has(beanFactory)
            ? AutoConfigurationPackages.get(beanFactory)
            : List.of()));
    }

    /**
     * 按给定的资源类构建目录，校验编码唯一且每个资源至少有一个受控字段
     *
     * @param resourceTypes 标注 {@link FieldPermissionResource} 的类
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public FieldPermissionRegistry(Collection<Class<?>> resourceTypes) {
        this.byResourceCode = load(Objects.requireNonNullElse(resourceTypes, List.of()));
        this.byTableKey = indexByTableKey(byResourceCode.values());
        log.info("字段级权限资源注册完成, resourceCount={}", byResourceCode.size());
    }

    /**
     * 在指定包下查找标注 {@link FieldPermissionResource} 的类
     *
     * @param basePackages 扫描的根包
     * @return {@link List} 资源类，按扫描顺序排列
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static List<Class<?>> findResourceTypes(Collection<String> basePackages) {
        if (ObjectUtils.isEmpty(basePackages)) {
            return List.of();
        }
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(FieldPermissionResource.class));
        return basePackages.stream()
            .flatMap(basePackage -> scanner.findCandidateComponents(basePackage).stream())
            .map(BeanDefinition::getBeanClassName)
            .filter(Objects::nonNull)
            .distinct()
            .<Class<?>>map(FieldPermissionRegistry::loadClass)
            .toList();
    }

    /**
     * 返回全部已登记的字段权限资源，按资源编码升序排列
     *
     * @return {@link List} 不可变资源元数据列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public List<ResourceMetadata> list() {
        return List.copyOf(byResourceCode.values());
    }

    /**
     * 按资源编码查找字段权限资源元数据
     *
     * @param resourceCode 资源编码
     * @return {@link Optional} 已登记资源；未登记时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public Optional<ResourceMetadata> findByCode(String resourceCode) {
        if (StringUtils.isBlank(resourceCode)) {
            return Optional.empty();
        }
        return Optional.ofNullable(byResourceCode.get(resourceCode));
    }

    /**
     * 按高级筛选表标识查找字段权限资源元数据
     *
     * @param tableKey 高级筛选表标识
     * @return {@link Optional} 已登记资源；未关联或未登记时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public Optional<ResourceMetadata> findByTableKey(String tableKey) {
        if (StringUtils.isBlank(tableKey)) {
            return Optional.empty();
        }
        return Optional.ofNullable(byTableKey.get(tableKey));
    }

    /**
     * 解析并校验资源类集合，建立不可变有序索引
     *
     * @param resourceTypes 待解析的资源类集合
     * @return {@link Map} 按资源编码升序排列的只读索引
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static Map<String, ResourceMetadata> load(Collection<Class<?>> resourceTypes) {
        if (ObjectUtils.isEmpty(resourceTypes)) {
            return Map.of();
        }
        return Collections.unmodifiableMap(resourceTypes.stream()
            .map(FieldPermissionRegistry::inspect)
            .collect(Collectors.toMap(
                ResourceMetadata::resourceCode,
                Function.identity(),
                (existing, _) -> {
                    throw new IllegalStateException("字段级权限资源编码重复: %s".formatted(existing.resourceCode()));
                },
                TreeMap::new)));
    }

    /**
     * 校验单个资源类注解与受控字段声明，提取不可变元数据
     *
     * @param type 资源类
     * @return {@link ResourceMetadata} 资源元数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static ResourceMetadata inspect(Class<?> type) {
        // 1. 校验类级别资源注解及必填元数据
        FieldPermissionResource resource = AnnotationUtils.findAnnotation(type, FieldPermissionResource.class);
        if (resource == null) {
            throw new IllegalStateException("类未标注 @FieldPermissionResource: %s".formatted(type.getName()));
        }
        if (StringUtils.isBlank(resource.resourceCode()) || StringUtils.isBlank(resource.labelKey())) {
            throw new IllegalStateException("@FieldPermissionResource 的 resourceCode 与 labelKey 不能为空: %s"
                .formatted(type.getName()));
        }

        // 2. 从子类向父类收集受控字段，保留声明顺序，同名字段以子类为准
        Map<String, FieldMetadata> fields = new LinkedHashMap<>();
        for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                FieldProtected annotation = field.getAnnotation(FieldProtected.class);
                if (annotation == null) {
                    continue;
                }
                if (StringUtils.isBlank(annotation.labelKey())) {
                    throw new IllegalStateException("@FieldProtected 的 labelKey 不能为空: %s.%s"
                        .formatted(type.getName(), field.getName()));
                }
                fields.putIfAbsent(field.getName(),
                    new FieldMetadata(field.getName(), annotation.labelKey(), annotation.editable(),
                        annotation.required()));
            }
        }

        // 3. 拒绝未声明受控字段的资源类，并封装为不可变资源元数据
        if (fields.isEmpty()) {
            throw new IllegalStateException("@FieldPermissionResource 至少需要标注一个 @FieldProtected 字段: %s"
                .formatted(type.getName()));
        }
        return new ResourceMetadata(resource.resourceCode(), resource.labelKey(),
            resource.tableKey(), List.copyOf(fields.values()));
    }

    /**
     * 按高级筛选表标识建立不可变索引，跳过未绑定筛选表的资源并校验表标识唯一
     *
     * @param resources 已解析的字段权限资源集合
     * @return {@link Map} 按高级筛选表标识检索的只读映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static Map<String, ResourceMetadata> indexByTableKey(Collection<ResourceMetadata> resources) {
        return Collections.unmodifiableMap(resources.stream()
            .filter(metadata -> StringUtils.isNotBlank(metadata.tableKey()))
            .collect(Collectors.toMap(
                ResourceMetadata::tableKey,
                Function.identity(),
                (existing, _) -> {
                    throw new IllegalStateException("字段级权限资源关联表标识重复: %s".formatted(existing.tableKey()));
                },
                LinkedHashMap::new)));
    }

    /**
     * 加载扫描到的类
     *
     * @param className 全限定类名
     * @return {@link Class} 已加载类
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static Class<?> loadClass(String className) {
        try {
            return ClassUtils.forName(className, FieldPermissionRegistry.class.getClassLoader());
        } catch (ClassNotFoundException ex) {
            throw new IllegalStateException("无法加载字段级权限资源类: %s".formatted(className), ex);
        }
    }

    /**
     * 单个字段权限资源的只读元数据
     *
     * @param resourceCode 资源稳定编码
     * @param labelKey     资源展示名称的国际化键
     * @param tableKey     关联的高级筛选表标识，未配置时为空字符串
     * @param fields       受控字段列表，按声明顺序排列
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public record ResourceMetadata(String resourceCode, String labelKey, String tableKey, List<FieldMetadata> fields) {

        /**
         * 规范化筛选表标识与字段列表为不可变副本
         */
        public ResourceMetadata {
            tableKey = StringUtils.trimToEmpty(tableKey);
            fields = List.copyOf(Objects.requireNonNullElse(fields, List.of()));
        }

        /**
         * 按字段键查找当前资源下的受控字段元数据
         *
         * @param fieldKey 字段键
         * @return {@link Optional} 受控字段元数据；不存在时为空
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-05
         */
        public Optional<FieldMetadata> findField(String fieldKey) {
            if (StringUtils.isBlank(fieldKey)) {
                return Optional.empty();
            }
            return fields.stream().filter(field -> fieldKey.equals(field.fieldKey())).findFirst();
        }
    }

    /**
     * 单个受控字段的只读元数据
     *
     * @param fieldKey 字段属性名
     * @param labelKey 字段展示名称的国际化键
     * @param editable 字段本身是否支持编辑
     * @param required 新增时是否必填
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public record FieldMetadata(String fieldKey, String labelKey, boolean editable, boolean required) {

        /**
         * 兼容仅指定可编辑性的构造方式，默认非必填
         *
         * @param fieldKey 字段属性名
         * @param labelKey 字段展示名称的国际化键
         * @param editable 字段本身是否支持编辑
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-20
         */
        public FieldMetadata(String fieldKey, String labelKey, boolean editable) {
            this(fieldKey, labelKey, editable, false);
        }

        /**
         * 未配置角色规则时，字段沿用声明的可编辑性
         *
         * @return {@link FieldPermissionLevel} 可编辑或只读
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-05
         */
        public FieldPermissionLevel defaultLevel() {
            return editable ? FieldPermissionLevel.EDITABLE : FieldPermissionLevel.READ_ONLY;
        }
    }
}
