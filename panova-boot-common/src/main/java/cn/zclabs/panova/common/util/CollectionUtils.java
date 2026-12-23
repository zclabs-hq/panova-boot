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

package cn.zclabs.panova.common.util;

import com.google.common.collect.Sets;
import org.apache.commons.lang3.ObjectUtils;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

/**
 * 集合拷贝、去重和增删差异工具
 * <p>
 * 差异结果保持输入顺序，可直接用于关联关系的批量新增和删除
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
public final class CollectionUtils {

    private CollectionUtils() {
    }

    /**
     * 创建不可变列表副本
     *
     * @param values 原集合，可为空
     * @param <T>    元素类型
     * @return {@link List} 不可变列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static <T> List<T> copyList(Collection<? extends T> values) {
        return values == null ? List.of() : List.copyOf(values);
    }

    /**
     * 创建不可变映射副本
     *
     * @param values 原映射，可为空
     * @param <K>    键类型
     * @param <V>    值类型
     * @return {@link Map} 不可变映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static <K, V> Map<K, V> copyMap(Map<? extends K, ? extends V> values) {
        return values == null ? Map.of() : Map.copyOf(values);
    }

    /**
     * 创建去掉 null 元素的不可变列表副本
     * <p>
     * 用于反序列化得到的配置列表，JSON 里的 null 元素没有业务含义
     *
     * @param values 原集合，可为空
     * @param <T>    元素类型
     * @return {@link List} 不可变列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static <T> List<T> copyNonNullList(Collection<? extends T> values) {
        return values == null ? List.of() : values.stream().filter(Objects::nonNull).collect(Collectors.toUnmodifiableList());
    }

    /**
     * 创建保持插入顺序的只读映射副本
     * <p>
     * 与 {@link #copyMap(Map)} 不同，保留原顺序且允许 null 值，用于表单变量这类值可能为空、展示依赖字段顺序的映射
     *
     * @param values 原映射，可为空
     * @param <K>    键类型
     * @param <V>    值类型
     * @return {@link Map} 只读映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static <K, V> Map<K, V> copyOrderedMap(Map<? extends K, ? extends V> values) {
        return values == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    /**
     * 计算两个集合的差异，并将“需新增集合 / 需删除集合”交给调用方处理
     *
     * @param originSet       原集合；允许为 null
     * @param targetSet       目标集合；允许为 null
     * @param handler         差异处理器，参数依次为新增集合、删除集合
     * @param noChangeHandler 无差异时的回调；允许为 null
     * @param <T>             集合元素类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static <T> void handleDifference(Set<T> originSet, Set<T> targetSet, BiConsumer<Set<T>, Set<T>> handler, Runnable noChangeHandler) {
        // null 按空集合处理，避免调用方重复判空
        Set<T> safeOriginSet = ObjectUtils.getIfNull(originSet, Set.of());
        Set<T> safeTargetSet = ObjectUtils.getIfNull(targetSet, Set.of());

        // 存在差异时交给调用方批量增删，否则执行无变更回调
        if (!safeOriginSet.equals(safeTargetSet)) {
            Set<T> addSet = new LinkedHashSet<>(Sets.difference(safeTargetSet, safeOriginSet));
            Set<T> removeSet = new LinkedHashSet<>(Sets.difference(safeOriginSet, safeTargetSet));
            handler.accept(addSet, removeSet);
        } else if (ObjectUtils.isNotEmpty(noChangeHandler)) {
            noChangeHandler.run();
        }
    }

    /**
     * 计算两个集合的差异，并将“需新增集合 / 需删除集合”交给调用方处理
     *
     * @param originSet 原集合；允许为 null
     * @param targetSet 目标集合；允许为 null
     * @param handler   差异处理器，参数依次为新增集合、删除集合
     * @param <T>       集合元素类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static <T> void handleDifference(Set<T> originSet, Set<T> targetSet, BiConsumer<Set<T>, Set<T>> handler) {
        handleDifference(originSet, targetSet, handler, null);
    }

    /**
     * 过滤 null 并去重，保持稳定遍历顺序
     *
     * @param elements 元素集合；允许为 null
     * @param <T>      元素类型
     * @return {@link Set} 去重后的元素集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static <T> Set<T> toUniqueSet(Collection<T> elements) {
        if (ObjectUtils.isEmpty(elements)) {
            return Set.of();
        }
        Set<T> set = new LinkedHashSet<>();
        elements.stream().filter(Objects::nonNull).forEach(set::add);
        return set;
    }
}
