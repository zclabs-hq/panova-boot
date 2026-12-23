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

import cn.zclabs.panova.common.constants.Chars;

/**
 * 物化路径的层级与祖先链，只做纯计算、不查库、不校验成环、不落库
 *
 * @param ancestors 逗号分隔的祖先节点 ID；根节点为 {@code "0"}
 * @param level     节点层级；根节点为 1
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
public record MaterializedPath(String ancestors, int level) {

    /**
     * 根节点路径：祖先链为 {@code "0"}，层级为 1
     *
     * @return {@link MaterializedPath} 根路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static MaterializedPath root() {
        return new MaterializedPath(Chars.ZERO, 1);
    }

    /**
     * 按父节点算出子节点路径
     *
     * @param parentAncestors 父节点祖先链
     * @param parentId        父节点 ID
     * @param parentLevel     父节点层级
     * @return {@link MaterializedPath} 子节点路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static MaterializedPath childOf(String parentAncestors, Long parentId, int parentLevel) {
        return new MaterializedPath(parentAncestors + Chars.COMMA + parentId, parentLevel + 1);
    }
}
