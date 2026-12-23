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
import cn.zclabs.panova.common.util.JsonUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * 字段级权限授权判定 SPI，由序列化修改器、写保护、初始化与业务导出调用
 * <p>
 * 方法会在接口输出与导出时频繁调用，实现应利用请求级或共享版本缓存避免重复查库
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
public interface FieldPermissionAuthorizer {

    /**
     * 自定义字段在字段权限与列标识中的统一前缀
     */
    String CUSTOM_FIELD_PREFIX = "ext.";

    /**
     * 默认放行实现：未装配业务实现时所有字段均按 {@link FieldPermissionLevel#EDITABLE} 处理
     */
    FieldPermissionAuthorizer ALLOW_ALL = _ -> Map.of();

    /**
     * 只在当前批次内复用字段定义和授权结果，下一批重新校验
     *
     * @param action 处理本批记录的操作
     * @param <T>    返回类型
     * @return {@code T} 本批处理结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    default <T> T inBatch(Supplier<T> action) {
        return action.get();
    }

    /**
     * 查询当前用户在指定资源下的生效字段权限映射（含固定受控字段与当前租户已启用的受控自定义字段）
     *
     * @param resourceCode 资源编码
     * @return {@link Map} 字段键到生效权限级别的映射，受控字段未单独配置时已补齐默认权限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    Map<String, FieldPermissionLevel> getResourceLevels(String resourceCode);

    /**
     * 查询当前用户在指定资源与字段上的生效权限级别
     *
     * @param resourceCode 资源编码
     * @param fieldKey     字段键
     * @return {@link FieldPermissionLevel} 生效权限级别，未配置时返回 {@link FieldPermissionLevel#EDITABLE}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    default FieldPermissionLevel getLevel(String resourceCode, String fieldKey) {
        if (StringUtils.isBlank(resourceCode) || StringUtils.isBlank(fieldKey)) {
            return FieldPermissionLevel.EDITABLE;
        }
        return Objects.requireNonNullElse(getResourceLevels(resourceCode).get(fieldKey), FieldPermissionLevel.EDITABLE);
    }

    /**
     * 返回当前用户在指定资源下可见的自定义字段原始键白名单
     * <p>
     * 仅返回已启用且未被设为 {@link FieldPermissionLevel#HIDDEN} 的原始键（不含 {@code ext.} 前缀）；
     * 返回 {@link Optional#empty()} 表示实现未接管动态字段目录，仅按隐藏规则剔除
     *
     * @param resourceCode 资源编码
     * @return {@link Optional} 可见自定义字段原始键集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    default Optional<Set<String>> visibleCustomFieldKeys(String resourceCode) {
        return Optional.empty();
    }

    /**
     * 判断单个扩展字段键是否对当前用户可见
     *
     * @param rawKey         原始扩展字段键（不含 {@code ext.} 前缀）
     * @param visibleExtKeys 可见自定义字段白名单，{@code null} 表示仅按隐藏规则过滤，空集合表示全部不可见
     * @param hiddenKeys     隐藏字段键集合
     * @return {@code boolean} 允许展示时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    static boolean isExtKeyVisible(String rawKey, @Nullable Set<String> visibleExtKeys, Set<String> hiddenKeys) {
        if (StringUtils.isBlank(rawKey)) {
            return false;
        }
        if (visibleExtKeys != null) {
            return visibleExtKeys.contains(rawKey);
        }
        return ObjectUtils.isEmpty(hiddenKeys) || !hiddenKeys.contains(CUSTOM_FIELD_PREFIX + rawKey);
    }

    /**
     * 解析扩展字段映射或 JSON 对象文本，并按权限剔除不可见键
     * <p>
     * 传入 {@code null} 或空白文本返回 {@code Optional.of(Map.of())}；
     * 非对象或 JSON 格式损坏返回 {@link Optional#empty()}，供调用方整体隐藏
     *
     * @param raw            原始扩展字段值（支持 {@link Map} 或 JSON 对象文本）
     * @param visibleExtKeys 可见自定义字段白名单，{@code null} 表示仅按隐藏规则过滤，空集合表示全部不可见
     * @param hiddenKeys     隐藏字段键集合
     * @return {@link Optional} 过滤后的可见扩展字段映射，无法解析时返回空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    static Optional<Map<String, Object>> parseAndFilterExtFields(Object raw, @Nullable Set<String> visibleExtKeys,
                                                                 Set<String> hiddenKeys) {
        if (Objects.isNull(raw)) {
            return Optional.of(Map.of());
        }
        // 1. 统一把 Map 或 JSON 对象文本转成可遍历映射，保留小数精度
        Map<?, ?> source;
        if (raw instanceof Map<?, ?> map) {
            source = map;
        } else if (raw instanceof CharSequence seq) {
            String text = StringUtils.trimToEmpty(seq.toString());
            if (StringUtils.isEmpty(text)) {
                return Optional.of(Map.of());
            }
            if (!text.startsWith("{")) {
                return Optional.empty();
            }
            try {
                source = JsonUtils.readMapWithExactDecimals(text);
            } catch (RuntimeException exception) {
                return Optional.empty();
            }
        } else {
            return Optional.empty();
        }
        // 2. 只复制当前用户可见的键，保留原始数据
        Map<String, Object> visible = new LinkedHashMap<>();
        source.forEach((key, value) -> {
            if (key instanceof String extKey && isExtKeyVisible(extKey, visibleExtKeys, hiddenKeys)) {
                visible.put(extKey, value);
            }
        });
        return Optional.of(visible);
    }

    /**
     * 根据权限级别映射筛选出级别为 {@link FieldPermissionLevel#HIDDEN} 的全部字段键（含固定字段与 {@code ext.*} 动态字段）
     *
     * @param levels 字段键到生效权限级别的映射，为空时返回空集合
     * @return {@link Set} 不可变的隐藏字段键集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    static Set<String> hiddenFieldKeys(Map<String, FieldPermissionLevel> levels) {
        if (ObjectUtils.isEmpty(levels)) {
            return Set.of();
        }
        return levels.entrySet().stream()
            .filter(entry -> entry.getValue() == FieldPermissionLevel.HIDDEN)
            .map(Map.Entry::getKey)
            .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * 查询当前用户在指定字段权限资源下被设为 {@link FieldPermissionLevel#HIDDEN} 的字段键集合
     *
     * @param resource 字段权限资源元数据，为空时返回空集合
     * @return {@link Set} 不可变的隐藏字段键集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    default Set<String> hiddenFieldKeys(FieldPermissionRegistry.ResourceMetadata resource) {
        if (Objects.isNull(resource)) {
            return Set.of();
        }
        return hiddenFieldKeys(getResourceLevels(resource.resourceCode()));
    }
}
