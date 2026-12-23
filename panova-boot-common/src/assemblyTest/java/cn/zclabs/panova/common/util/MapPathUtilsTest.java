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

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link MapPathUtils} 点分路径读取与展开单元测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
class MapPathUtilsTest {

    @Test
    void readsDirectAndNestedDotPathsSafely() {
        Map<String, Object> root = Map.of(
            "order.flat", "directValue",
            "order", Map.of(
                "billNo", "SO-1001",
                "qty", 12,
                "customer", Map.of("name", "Panova")
            )
        );

        assertThat(MapPathUtils.readPath(root, "order.flat")).isEqualTo("directValue");
        assertThat(MapPathUtils.readPath(root, "order.customer.name")).isEqualTo("Panova");
        assertThat(MapPathUtils.readPath(root, "order.missing")).isNull();
        assertThat(MapPathUtils.readPath(root, "order.billNo.sub")).isNull();
        assertThat(MapPathUtils.readPath(root, "   ")).isNull();
        assertThat(MapPathUtils.readPath(null, "order.billNo")).isNull();

        assertThat(MapPathUtils.readText(root, "order.qty")).isEqualTo("12");
        assertThat(MapPathUtils.readText(root, "order.missing")).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void expandsDotPathsSharingPrefixesAndReplacingNonMapNodes() {
        assertThat(MapPathUtils.expandDotPaths(null)).isEmpty();
        assertThat(MapPathUtils.expandDotPaths(Map.of())).isEmpty();

        Map<String, Object> flat = new LinkedHashMap<>();
        flat.put("simple", "顶部");
        flat.put("order.billNo", "单据号");
        flat.put("order.customer.name", "客户名称");
        flat.put("   ", "ignored");
        flat.put("node", "scalar");
        flat.put("node.child", "覆盖标量");

        Map<String, Object> expanded = MapPathUtils.expandDotPaths(flat);
        assertThat(expanded).containsKey("simple").containsEntry("simple", "顶部");
        assertThat(expanded).doesNotContainKey("   ");
        assertThat((Map<String, Object>) expanded.get("order")).containsEntry("billNo", "单据号");
        Map<String, Object> customer = (Map<String, Object>) ((Map<String, Object>) expanded.get("order")).get("customer");
        assertThat(customer).containsEntry("name", "客户名称");
        assertThat((Map<String, Object>) expanded.get("node")).containsEntry("child", "覆盖标量");
    }
}
