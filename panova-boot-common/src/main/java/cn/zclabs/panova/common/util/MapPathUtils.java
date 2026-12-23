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

import cn.zclabs.panova.common.constants.Chars;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 嵌套 Map 点分路径读写工具类
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
public final class MapPathUtils {

    private MapPathUtils() {
    }

    /**
     * 按点分路径读取嵌套 {@link Map} 中的原始值，任意层级缺失或非映射时返回 {@code null}
     *
     * @param root 根对象
     * @param path 点分字段路径（如 {@code order.customer.name}）
     * @return {@link Object} 路径对应的字段值或 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static Object readPath(Object root, String path) {
        if (root == null || StringUtils.isBlank(path)) {
            return null;
        }
        if (root instanceof Map<?, ?> directMap && directMap.containsKey(path)) {
            return directMap.get(path);
        }
        String[] segments = StringUtils.split(path, Chars.DOT);
        if (segments.length == 0) {
            return null;
        }
        Object current = root;
        for (String segment : segments) {
            if (!(current instanceof Map<?, ?> map)) {
                return null;
            }
            current = map.get(segment);
            if (current == null) {
                return null;
            }
        }
        return current;
    }

    /**
     * 按点分路径读取嵌套 {@link Map} 中的文本值，缺失时返回空串
     *
     * @param root 根对象
     * @param path 点分字段路径
     * @return {@link String} 字段的文本值，缺失时返回空字符串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static String readText(Object root, String path) {
        return Objects.toString(readPath(root, path), Chars.EMPTY);
    }

    /**
     * 按点号拆分键名，将扁平映射展开为嵌套 {@link Map}，保留原有顺序
     *
     * @param flatMap 扁平键值对映射，允许为空
     * @return {@link Map} 展开后的嵌套映射（空输入返回空不可变映射）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static Map<String, Object> expandDotPaths(Map<String, ?> flatMap) {
        if (ObjectUtils.isEmpty(flatMap)) {
            return Map.of();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        flatMap.forEach((key, value) -> {
            if (StringUtils.isBlank(key)) {
                return;
            }
            String[] segments = StringUtils.split(key, Chars.DOT);
            if (segments.length > 0) {
                putNested(result, segments, 0, value);
            }
        });
        return result;
    }

    /**
     * 递归把路径段写入目标嵌套映射
     *
     * @param target   当前层级映射
     * @param segments 拆分后的路径段数组
     * @param index    当前处理的路径段下标
     * @param value    叶子节点值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static void putNested(Map<String, Object> target, String[] segments, int index, Object value) {
        String segment = segments[index];
        if (index == segments.length - 1) {
            target.put(segment, value);
            return;
        }
        Map<String, Object> next = childMap(target, segment);
        putNested(next, segments, index + 1, value);
    }

    /**
     * 获取或创建下一层可写的 {@link Map}，原值不是映射时替换为新的映射
     *
     * @param target  当前层级映射
     * @param segment 子节点键名
     * @return {@link Map} 下一层映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> childMap(Map<String, Object> target, String segment) {
        Object existing = target.get(segment);
        if (existing instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        Map<String, Object> created = new LinkedHashMap<>();
        target.put(segment, created);
        return created;
    }
}
