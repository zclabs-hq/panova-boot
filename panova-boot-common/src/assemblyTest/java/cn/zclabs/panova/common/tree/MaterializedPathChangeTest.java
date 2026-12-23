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

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 物化路径改写只触及移动节点的下级
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-18
 */
class MaterializedPathChangeTest {

    @Test
    void rewritesExactSubtreeAndLevelWithoutTouchingSimilarPrefix() {
        TestNode existing = new TestNode(10L, 1L, "0,1", 3);
        TestNode moved = new TestNode(10L, 3L, "0,2,3", 4);
        TestNode child = new TestNode(11L, 10L, "0,1,10", 4);
        TestNode grandchild = new TestNode(12L, 11L, "0,1,10,11", 5);
        TestNode other = new TestNode(13L, 100L, "0,1,100", 4);

        MaterializedPathChange change = MaterializedPathChange.between(existing, moved);
        assertTrue(change.parentChanged());
        change.rewriteDescendantPaths(List.of(child, grandchild, other), moved);

        assertEquals("0,2,3,10", child.getAncestors());
        assertEquals("0,2,3,10,11", grandchild.getAncestors());
        assertEquals("0,1,100", other.getAncestors());
        assertEquals(5, child.getLevel());
        assertEquals(6, grandchild.getLevel());
    }

    @Test
    void unchangedParentDoesNotRewriteDescendants() {
        TestNode existing = new TestNode(10L, 1L, "0,1", 3);
        TestNode incoming = new TestNode(10L, 1L, "0,1", 3);
        TestNode child = new TestNode(11L, 10L, "0,1,10", 4);
        MaterializedPathChange change = MaterializedPathChange.between(existing, incoming);

        assertFalse(change.parentChanged());
        change.rewriteDescendantPaths(List.of(child), incoming);
        assertEquals("0,1,10", child.getAncestors());
    }

    private static final class TestNode implements MaterializedPathChange.Node {

        /** 节点 ID */
        private final Long id;
        /** 父节点 ID */
        private final Long parentId;
        /** 祖先路径 */
        private String ancestors;
        /** 节点层级 */
        private Integer level;

        private TestNode(Long id, Long parentId, String ancestors, Integer level) {
            this.id = id;
            this.parentId = parentId;
            this.ancestors = ancestors;
            this.level = level;
        }

        @Override
        public Long getId() {
            return id;
        }

        @Override
        public Long getParentId() {
            return parentId;
        }

        @Override
        public String getAncestors() {
            return ancestors;
        }

        @Override
        public void setAncestors(String ancestors) {
            this.ancestors = ancestors;
        }

        @Override
        public Integer getLevel() {
            return level;
        }

        @Override
        public void setLevel(Integer level) {
            this.level = level;
        }
    }
}
