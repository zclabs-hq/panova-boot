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

package cn.zclabs.panova.infrastructure.persistence.tenant;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mockStatic;

/**
 * 租户忽略表清单：汇总 DO 注解和声明方，按不带 schema 的小写表名匹配，启动完成前不缓存
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
class TenantIgnoreTableRegistryTest {

    @Test
    void collectsAnnotatedTablesAndProviderTablesAndMatchesNormalizedNames() {
        List<TableInfo> tables = tableInfos(GlobalDO.class, SchemaDO.class, TenantDO.class);
        try (MockedStatic<TableInfoHelper> helper = mockStatic(TableInfoHelper.class, CALLS_REAL_METHODS)) {
            helper.when(TableInfoHelper::getTableInfos).thenReturn(tables);
            var registry = new TenantIgnoreTableRegistry(List.of(() -> Set.of("XML_Only")));
            registry.afterSingletonsInstantiated();

            assertEquals(Set.of("t_global", "t_schema", "xml_only"), registry.tableNames());
            assertTrue(registry.isIgnored("T_GLOBAL"));
            assertTrue(registry.isIgnored("public.t_schema"));
            assertTrue(registry.isIgnored("\"xml_only\""));
            assertTrue(registry.isIgnored("cte_tree"));
            assertFalse(registry.isIgnored("t_tenant"));
            assertFalse(registry.isIgnored(" "));
        }
    }

    @Test
    void lookupsBeforeStartupAreNotCachedSoLaterMappersAreIncluded() {
        List<TableInfo> tables = new ArrayList<>(tableInfos(GlobalDO.class));
        try (MockedStatic<TableInfoHelper> helper = mockStatic(TableInfoHelper.class, CALLS_REAL_METHODS)) {
            helper.when(TableInfoHelper::getTableInfos).thenAnswer(invocation -> List.copyOf(tables));
            var registry = new TenantIgnoreTableRegistry(List.of());

            assertFalse(registry.isIgnored("t_schema"));
            tables.addAll(tableInfos(SchemaDO.class));
            assertTrue(registry.isIgnored("t_schema"));

            registry.afterSingletonsInstantiated();
            tables.clear();
            assertTrue(registry.isIgnored("t_schema"));
        }
    }

    @Test
    void blankProviderTableNameFailsStartup() {
        var registry = new TenantIgnoreTableRegistry(List.of(() -> Set.of(" ")));

        assertThrows(IllegalStateException.class, registry::afterSingletonsInstantiated);
    }

    private static List<TableInfo> tableInfos(Class<?>... types) {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new Configuration(), "test");
        return List.of(types).stream().map(type -> TableInfoHelper.initTableInfo(assistant, type)).toList();
    }

    @TenantIgnoreTable
    @TableName("t_global")
    private static class GlobalDO {
        /** 主键 */
        @TableId
        private Long id;
    }

    @TenantIgnoreTable
    @TableName(value = "t_schema", schema = "public")
    private static class SchemaDO {
        /** 主键 */
        @TableId
        private Long id;
    }

    @TableName("t_tenant")
    private static class TenantDO {
        /** 主键 */
        @TableId
        private Long id;
    }
}
