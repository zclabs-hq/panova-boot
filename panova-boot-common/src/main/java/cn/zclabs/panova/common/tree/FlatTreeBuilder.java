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

package cn.zclabs.panova.common.tree;

import org.apache.commons.lang3.ObjectUtils;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 按输入顺序将平铺节点组装成树，父节点缺失或为根标识时作为根节点
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
public final class FlatTreeBuilder {

    /**
     * 顶级节点的 parentId，菜单、部门、组织等树形表的顶级记录都以它作为父节点 ID
     */
    public static final long ROOT_PARENT_ID = 0L;

    private FlatTreeBuilder() {
    }

    /**
     * 构建父子树
     *
     * @param nodes          平铺节点
     * @param rootParentId   根节点使用的 parentId
     * @param idGetter       节点 ID 读取方法
     * @param parentIdGetter 父节点 ID 读取方法
     * @param childrenGetter 子节点列表读取方法
     * @param <T>            节点类型
     * @return {@link List} 根节点列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static <T> List<T> build(Collection<T> nodes, Long rootParentId, Function<T, Long> idGetter,
                                    Function<T, Long> parentIdGetter, Function<T, List<T>> childrenGetter) {
        if (ObjectUtils.isEmpty(nodes)) {
            return List.of();
        }

        // 先建立完整索引，父节点不必排在子节点前面
        // LinkedHashMap 保留输入顺序，重复 ID 使用最后出现的节点
        Map<Long, T> nodesById = nodes.stream()
            .collect(Collectors.toMap(idGetter, Function.identity(), (_, second) -> second, LinkedHashMap::new));

        List<T> roots = new ArrayList<>();
        nodesById.values().forEach(node -> {
            Long parentId = parentIdGetter.apply(node);
            // 根标识和孤儿节点没有可挂载的父节点，统一进入根列表
            T parent = Objects.equals(parentId, rootParentId) ? null : nodesById.get(parentId);
            // 其他节点挂到父节点的 children 列表
            List<T> target = parent == null ? roots : childrenGetter.apply(parent);
            target.add(node);
        });
        return roots;
    }
}
