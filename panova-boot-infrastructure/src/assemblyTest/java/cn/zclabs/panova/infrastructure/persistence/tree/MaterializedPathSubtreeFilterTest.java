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

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 物化路径子树过滤器测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-18
 */
class MaterializedPathSubtreeFilterTest {

    @Test
    void collectsSelfAndDescendants() {
        List<Row> rows = List.of(
            row(1L, "0"),
            row(2L, "0,1"),
            row(3L, "0,1,2"),
            row(9L, "0"));
        Set<Long> result = MaterializedPathSubtreeFilter.filterIds(
            rows, roots(1L), true, true, Row::id, Row::ancestors);
        assertEquals(Set.of(1L, 2L, 3L), result);
    }

    @Test
    void emptyRootsReturnEmptySet() {
        assertTrue(MaterializedPathSubtreeFilter.filterIds(
            List.of(row(1L, "0")), roots(), true, true, Row::id, Row::ancestors).isEmpty());
    }

    @Test
    void noRequestedRangeReturnsEmptyWithoutReadingAncestors() {
        Set<Long> result = MaterializedPathSubtreeFilter.filterIds(
            List.of(row(1L, "0")), roots(1L), false, false, Row::id,
            row -> {
                throw new AssertionError("不应读取祖先路径");
            });
        assertTrue(result.isEmpty());
    }

    @Test
    void selfOnlyDoesNotReadAncestors() {
        Set<Long> result = MaterializedPathSubtreeFilter.filterIds(
            List.of(row(1L, "0"), row(2L, "0,1")), roots(1L), true, false, Row::id,
            row -> {
                throw new AssertionError("只查自身时不应读取祖先路径");
            });
        assertEquals(Set.of(1L), result);
    }

    @Test
    void matchesCompleteAncestorIdsAndIgnoresMalformedTokens() {
        List<Row> rows = List.of(
            row(11L, "0,11"),
            row(12L, "0, 1 ,bad"),
            row(13L, "0,broken"));
        Set<Long> result = MaterializedPathSubtreeFilter.filterIds(
            rows, roots(1L), false, true, Row::id, Row::ancestors);
        assertEquals(Set.of(12L), result);
    }

    @Test
    void ignoresNullAndDuplicateRootIds() {
        Set<Long> result = MaterializedPathSubtreeFilter.filterIds(
            List.of(row(1L, "0"), row(2L, "0,1")), roots(null, 1L, 1L), true, true,
            Row::id, Row::ancestors);
        assertEquals(Set.of(1L, 2L), result);
    }

    @Test
    void childrenOnlyExcludesRootNestedUnderAnotherRoot() {
        List<Row> rows = List.of(
            row(1L, "0"),
            row(2L, "0,1"),
            row(3L, "0,1,2"),
            row(4L, "0,1"));
        Set<Long> result = MaterializedPathSubtreeFilter.filterIds(
            rows, roots(1L, 2L), false, true, Row::id, Row::ancestors);
        assertEquals(Set.of(3L, 4L), result);
    }

    private static Set<Long> roots(Long... rootIds) {
        return MaterializedPathSubtreeFilter.normalizeRootIds(Arrays.asList(rootIds));
    }

    private static Row row(Long id, String ancestors) {
        return new Row(id, ancestors);
    }

    /**
     * 验证物化路径筛选的测试记录
     *
     * @param id        记录主键
     * @param ancestors 记录的祖先路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    private record Row(Long id, String ancestors) {
    }
}
