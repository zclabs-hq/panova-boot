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

import java.util.Collection;
import java.util.Objects;

/**
 * 物化路径节点的父级变化及移动前路径
 *
 * @param parentChanged 父级是否变化
 * @param oldAncestors  移动前的祖先路径
 * @param oldLevel      移动前的层级
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
public record MaterializedPathChange(boolean parentChanged, String oldAncestors, Integer oldLevel) {

    /**
     * 比较两个节点的父级并固定移动前路径
     *
     * @param existing 移动前节点
     * @param incoming 待保存节点
     * @return {@link MaterializedPathChange} 路径变化
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static MaterializedPathChange between(Node existing, Node incoming) {
        return new MaterializedPathChange(!Objects.equals(existing.getParentId(), incoming.getParentId()),
            existing.getAncestors(), existing.getLevel());
    }

    /**
     * 用新前缀改写移动节点的下级路径，并修正层级
     *
     * @param descendants 移动节点的下级，不包含节点自身
     * @param moved       已计算新路径的移动节点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public void rewriteDescendantPaths(Collection<? extends Node> descendants, Node moved) {
        if (!parentChanged || descendants.isEmpty()) {
            return;
        }
        String oldPrefix = oldAncestors + Chars.COMMA + moved.getId();
        String newPrefix = moved.getAncestors() + Chars.COMMA + moved.getId();
        int levelDelta = moved.getLevel() - oldLevel;
        for (Node descendant : descendants) {
            String ancestors = descendant.getAncestors();
            if (Objects.equals(ancestors, oldPrefix) || ancestors.startsWith(oldPrefix + Chars.COMMA)) {
                descendant.setAncestors(newPrefix + ancestors.substring(oldPrefix.length()));
                descendant.setLevel(descendant.getLevel() + levelDelta);
            }
        }
    }

    /**
     * 物化路径计算所需的节点属性
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public interface Node {
        /**
         * @return {@link Long} 节点 ID
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        Long getId();

        /**
         * @return {@link Long} 父节点 ID
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        Long getParentId();

        /**
         * @return {@link String} 祖先路径
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        String getAncestors();

        /**
         * @param ancestors 祖先路径
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        void setAncestors(String ancestors);

        /**
         * @return {@link Integer} 节点层级
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        Integer getLevel();

        /**
         * @param level 节点层级
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        void setLevel(Integer level);
    }
}
