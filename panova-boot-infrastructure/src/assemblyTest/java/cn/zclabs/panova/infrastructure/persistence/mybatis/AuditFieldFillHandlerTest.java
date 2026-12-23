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

package cn.zclabs.panova.infrastructure.persistence.mybatis;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableFieldInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import cn.zclabs.panova.common.context.BackgroundIdentity;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.dataobject.SalesOrderDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageTemplateDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysRecycleBinDO;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.Serial;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 审计字段和新增时的组织部门归属填充
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-18
 */
class AuditFieldFillHandlerTest {

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void updateOverwritesAuditFieldsReadWithTheRow() {
        // 先读后改的行带着上一次的修改人，写回时要换成本次修改人
        UserContextHolder.set(new UserContext(7L, "acct", "本次修改人", null, null, List.of(), List.of(), List.of(),
            null, null, List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, UserContext.Session.platform()));
        Instant before = Instant.parse("2026-11-01T00:00:00Z");
        Row row = new Row();
        row.setUpdatedAt(before);
        row.setUpdatedBy(9L);
        row.setUpdatedByName("上次修改人");

        new AuditFieldFillHandler().updateFill(SystemMetaObject.forObject(row));

        assertThat(row.getUpdatedBy()).isEqualTo(7L);
        assertThat(row.getUpdatedByName()).isEqualTo("本次修改人");
        assertThat(row.getUpdatedAt()).isAfter(before);
    }

    @Test
    void insertFillsTheSessionOrganizationAndDepartmentInTheWorker() {
        var user = UserContext.builder().userId(7L).timeZone(TimeZones.DEFAULT_ID)
            .primaryOrgId(100L).primaryDeptId(200L).build();
        bindSession();
        var table = TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
            SalesOrderDO.class);
        assertThat(table.getFieldList()).filteredOn(TableFieldInfo::isWithInsertFill)
            .extracting(TableFieldInfo::getProperty).contains("orgId", "deptId");

        var row = new SalesOrderDO();
        var handler = new AuditFieldFillHandler();
        BackgroundIdentity.runInWorkspace("import", 1L, () ->
            BackgroundIdentity.callAsInitiator(user, List.of("sls:order:import"), () -> {
                handler.insertFill(SystemMetaObject.forObject(row));
                return null;
            }));

        assertThat(row.getOrgId()).isEqualTo(10L);
        assertThat(row.getDeptId()).isEqualTo(20L);
    }

    @Test
    void insertOnlyFillsAnEmptyAffiliationField() {
        bindSession();
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), SalesOrderDO.class);
        var row = new SalesOrderDO();
        row.setOrgId(30L);

        new AuditFieldFillHandler().insertFill(SystemMetaObject.forObject(row));

        assertThat(row.getOrgId()).isEqualTo(30L);
        assertThat(row.getDeptId()).isEqualTo(20L);
    }

    @Test
    void updateDoesNotFillAffiliationColumns() {
        bindSession();
        var row = new SalesOrderDO();

        new AuditFieldFillHandler().updateFill(SystemMetaObject.forObject(row));

        assertThat(row.getOrgId()).isNull();
        assertThat(row.getDeptId()).isNull();
    }

    @Test
    void temporaryPlatformSessionDoesNotFillAffiliation() {
        bindSession();
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), SalesOrderDO.class);
        var row = new SalesOrderDO();

        UserContextHolder.runInPlatform(() -> new AuditFieldFillHandler().insertFill(SystemMetaObject.forObject(row)));

        assertThat(row.getOrgId()).isNull();
        assertThat(row.getDeptId()).isNull();
    }

    @Test
    void unboundExecutionFillsSystemAuditButNoAffiliation() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), SalesOrderDO.class);
        var row = new SalesOrderDO();

        new AuditFieldFillHandler().insertFill(SystemMetaObject.forObject(row));

        assertThat(row.getCreatedBy()).isEqualTo(UserContext.ofSystem().userId());
        assertThat(row.getOrgId()).isNull();
        assertThat(row.getDeptId()).isNull();
    }

    @Test
    void insertFillSetsInitialVersionForHasVersionEntitiesAndKeepsExistingVersion() {
        var configuration = new MybatisConfiguration();
        var assistant = new MapperBuilderAssistant(configuration, "");
        for (Class<?> type : List.of(Row.class, SalesOrderDO.class, SysMessageTemplateDO.class, SysRecycleBinDO.class)) {
            var table = TableInfoHelper.initTableInfo(assistant, type);
            assertThat(table.getFieldList()).filteredOn(TableFieldInfo::isWithInsertFill)
                .extracting(TableFieldInfo::getProperty).contains("version");
        }

        var handler = new AuditFieldFillHandler();
        var row = new Row();
        handler.insertFill(SystemMetaObject.forObject(row));
        assertThat(row.getVersion()).isZero();

        var existing = new Row();
        existing.setVersion(5);
        handler.insertFill(SystemMetaObject.forObject(existing));
        assertThat(existing.getVersion()).isEqualTo(5);

        var template = new SysMessageTemplateDO();
        handler.insertFill(SystemMetaObject.forObject(template));
        assertThat(template.getVersion()).isZero();

        var recycleBin = new SysRecycleBinDO();
        handler.insertFill(SystemMetaObject.forObject(recycleBin));
        assertThat(recycleBin.getVersion()).isZero();
    }

    @Test
    void updateFillDoesNotModifyVersion() {
        bindSession();
        var row = new Row();

        new AuditFieldFillHandler().updateFill(SystemMetaObject.forObject(row));

        assertThat(row.getVersion()).isNull();
    }

    private static void bindSession() {
        UserContextHolder.set(UserContext.ofSystem().withSession(UserContext.Session.tenant(1L, 2L, 10L, 20L, null)));
    }

    /**
     * 只带基类字段的数据对象
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    private static final class Row extends BaseDO {

        /**
         * 序列化版本号
         */
        @Serial
        private static final long serialVersionUID = 1L;
    }
}
