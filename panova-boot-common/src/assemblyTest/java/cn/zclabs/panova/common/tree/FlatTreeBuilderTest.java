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

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 平铺节点建树测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-18
 */
class FlatTreeBuilderTest {

    @Test
    void attachesChildrenRegardlessOfInputOrderAndKeepsOrphansAsRoots() {
        Node child = node(2L, 1L);
        Node root = node(1L, 0L);
        Node orphan = node(3L, 99L);

        List<Node> roots = FlatTreeBuilder.build(
            List.of(child, root, orphan), 0L, Node::id, Node::parentId, Node::children);

        assertEquals(List.of(root, orphan), roots);
        assertEquals(List.of(child), root.children());
    }

    @Test
    void emptyInputReturnsEmptyTree() {
        assertTrue(FlatTreeBuilder.build(
            List.<Node>of(), 0L, Node::id, Node::parentId, Node::children).isEmpty());
    }

    private static Node node(Long id, Long parentId) {
        return new Node(id, parentId, new ArrayList<>());
    }

    /**
     * 树构建测试使用的节点
     *
     * @param id       节点 ID
     * @param parentId 父节点 ID
     * @param children 树构建后挂载的子节点列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    private record Node(Long id, Long parentId, List<Node> children) {
    }
}
