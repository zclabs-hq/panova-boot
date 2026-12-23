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

package cn.zclabs.panova.infrastructure.persistence.changetracking;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.config.GlobalConfig;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.Serial;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import cn.zclabs.panova.infrastructure.persistence.changetracking.fixture.CatalogProbeDO;

/**
 * 变更追踪表目录：注解列与表名
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-05
 */
class ChangeTrackingTableCatalogTest {

    @BeforeAll
    static void registerTable() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        GlobalConfig globalConfig = GlobalConfigUtils.defaults();
        globalConfig.getDbConfig().setLogicDeleteField("deleted");
        GlobalConfigUtils.setGlobalConfig(configuration, globalConfig);
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, ProbeDO.class);
        TableInfoHelper.initTableInfo(assistant, CatalogProbeDO.class);
    }

    @Test
    void inspectReadsIgnoredAndMaskedColumns() {
        ChangeTrackingTableCatalog catalog = new ChangeTrackingTableCatalog(List.of("cn.zclabs.panova.infrastructure.persistence.changetracking"));
        ChangeTrackingTableCatalog.TrackedTable table = catalog.inspect(ProbeDO.class).orElseThrow();
        assertEquals("t_probe", table.tableName());
        assertEquals(Set.of("scratch"), table.ignoredColumns());
        assertEquals(Set.of("api_key"), table.maskedColumns());
    }

    @Test
    void scanFindsAnnotatedDoAfterTableInfoReady() {
        ChangeTrackingTableCatalog catalog = new ChangeTrackingTableCatalog(
            List.of("cn.zclabs.panova.infrastructure.persistence.changetracking.fixture"));
        assertTrue(catalog.trackedTables().contains("t_catalog_probe"));
        ChangeTrackingTableCatalog.TrackedTable scanned = catalog.inspect(CatalogProbeDO.class).orElseThrow();
        assertEquals(Set.of("scratch"), scanned.ignoredColumns());
        assertEquals(Set.of("api_key"), scanned.maskedColumns());
    }

    /**
     * 探测实体
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @ChangeTracked
    @TableName("t_probe")
    static class ProbeDO extends BaseDO {

            @Serial
        private static final long serialVersionUID = 3765355442424517407L;

        /**
         * 用于验证普通字段采集行为的测试名称
         */
        private String name;

        /**
         * 用于验证变更审计敏感值遮罩的字段
         */
        @ChangeMasked
        private String apiKey;

        /**
         * 用于验证变更审计忽略规则的临时字段
         */
        @ChangeIgnored
        private String scratch;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getScratch() {
            return scratch;
        }

        public void setScratch(String scratch) {
            this.scratch = scratch;
        }
    }
}
