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

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 物化路径公式：根节点和非根节点
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-18
 */
class MaterializedPathTest {

    @Test
    void rootUsesZeroAncestorsAndFirstLevel() {
        MaterializedPath root = MaterializedPath.root();
        assertEquals("0", root.ancestors());
        assertEquals(1, root.level());
    }

    @Test
    void childAppendsParentIdAndIncrementsLevel() {
        MaterializedPath child = MaterializedPath.childOf("0", 10L, 1);
        assertEquals("0,10", child.ancestors());
        assertEquals(2, child.level());
    }
}
