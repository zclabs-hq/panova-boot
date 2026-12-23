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

package cn.zclabs.panova.infrastructure.persistence.tree;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.util.CollectionUtils;
import com.google.common.primitives.Longs;
import org.apache.commons.lang3.StringUtils;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 根据物化路径筛选一棵或多棵子树的节点 ID
 * <p>
 * 本类只处理 Repository 已经查出的行，不查询数据库，也不判断租户、删除状态或启用状态
 * 调用方必须先限定可参与计算的行，避免把其他租户或无效节点带入结果
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
public final class MaterializedPathSubtreeFilter {

    private MaterializedPathSubtreeFilter() {
    }

    /**
     * 过滤空值并按传入顺序去重；调用方在查询前使用该结果，避免无效根节点进入 SQL
     *
     * @param rootIds 原始根节点 ID
     * @return {@link Set} 可直接用于查询和子树筛选的根节点集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static Set<Long> normalizeRootIds(Collection<Long> rootIds) {
        return CollectionUtils.toUniqueSet(rootIds);
    }

    /**
     * 按调用方指定的范围筛选根节点和下级节点
     * <p>
     * {@code includeSelf} 和 {@code includeChildren} 都为 {@code false} 时直接返回空集合
     * {@code includeSelf} 为 {@code false} 时所有根节点都不返回，即使某个根节点同时是另一个根节点的下级
     * {@code rootIds} 必须先经过 {@link #normalizeRootIds(Collection)}，返回顺序跟随输入行顺序
     * {@code rows} 来自 MyBatis 查询，调用方保证集合、行对象和主键都不为 {@code null}
     *
     * @param rows            已由 Repository 限定范围的行
     * @param rootIds         已规范化的子树根节点 ID
     * @param includeSelf     是否返回根节点本身
     * @param includeChildren 是否返回根节点的下级
     * @param idGetter        行主键读取方法
     * @param ancestorsGetter 祖先路径读取方法
     * @param <T>             持久化行类型
     * @return {@link Set} 根节点和下级节点 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static <T> Set<Long> filterIds(Collection<T> rows, Set<Long> rootIds, boolean includeSelf,
                                          boolean includeChildren, Function<T, Long> idGetter,
                                          Function<T, String> ancestorsGetter) {
        if (!includeSelf && !includeChildren) {
            return Set.of();
        }
        return rows.stream()
            .<Long>mapMulti((row, result) -> {
                Long id = idGetter.apply(row);
                // 根节点是否返回只看 includeSelf，即使它也是另一个根节点的下级
                if (rootIds.contains(id)) {
                    if (includeSelf) {
                        result.accept(id);
                    }
                } else if (includeChildren && containsAncestor(ancestorsGetter.apply(row), rootIds)) {
                    result.accept(id);
                }
            })
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /**
     * 判断逗号分隔的祖先路径是否包含任一根节点
     * <p>
     * 必须按完整节点解析，不能直接使用字符串包含判断，否则根节点 {@code 1} 会误命中节点 {@code 11}
     *
     * @param ancestors 祖先串
     * @param rootIds   根节点 ID
     * @return {@code boolean} 包含时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    private static boolean containsAncestor(String ancestors, Set<Long> rootIds) {
        return Stream.ofNullable(StringUtils.split(ancestors, Chars.COMMA))
            .flatMap(Arrays::stream)
            .map(String::trim)
            .map(Longs::tryParse)
            .filter(Objects::nonNull)
            .anyMatch(rootIds::contains);
    }
}
