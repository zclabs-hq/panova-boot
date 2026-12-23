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

package cn.zclabs.panova.modules.system.infrastructure.persistence.repository;

import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeAssignment;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeCompiler;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.*;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import cn.zclabs.panova.common.context.*;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.infrastructure.datascope.*;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTableRegistry;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantLineScopeHandler;
import cn.zclabs.panova.infrastructure.tablefilter.compile.ResourceFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterStatementRegistry;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableRegistry;
import cn.zclabs.panova.modules.system.application.assembler.SysFileAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileQueryDTO;
import cn.zclabs.panova.modules.system.application.service.SysFileService;
import cn.zclabs.panova.modules.system.controller.SysFileController;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileOverviewVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysFileDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysFileMapper;
import jakarta.validation.Validation;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.*;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.*;
import java.sql.*;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 用真实 XML 和租户、数据范围拦截器检查文件查询范围；数据库为隔离 H2
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-16
 */
class SysFileSqlSessionTest {
    /** 隔离数据库会话 */
    private SqlSession session;

    /** 供启动 SQL 绑定检查使用的真实工厂 */
    private SqlSessionFactory factory;

    /** 文件 Mapper */
    private SysFileMapper mapper;

    /** 使用真实 Mapper 检查业务条件的仓储实现 */
    private SysFileRepositoryImpl repository;

    /** 文件管理自身的数据范围 */
    private DataScopeRuntimeProvider runtime;

    @BeforeEach
    void setup() throws Exception {
        var source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:file_%s;MODE=PostgreSQL;DB_CLOSE_DELAY=-1".formatted(UUID.randomUUID()));
        String migration = Files.readString(
            Path.of("src/main/resources/db/migration/V1.0.0_1__init_schema.sql"));
        int start = migration.indexOf("CREATE TABLE sys_file\n(");
        String table = migration.substring(start, migration.indexOf("CREATE INDEX", start))
            .replace("TIMESTAMPTZ(6)", "TIMESTAMP(6) WITH TIME ZONE");
        try (Connection connection = source.getConnection(); Statement sql = connection.createStatement()) {
            sql.execute(table);
            sql.execute("""
                INSERT INTO sys_file (id, original_name, extension, mime_type, file_type, size_bytes, storage_code, object_key,
                    business_module, business_type, business_id, business_no, tenant_id, created_by, deleted)
                VALUES
                (1,'one.txt','txt','text/plain','document',1,'local','1',NULL,NULL,NULL,NULL,10,1,0),
                (2,'two.txt','txt','text/plain','document',1,'local','2','sales',NULL,NULL,NULL,10,1,0),
                (3,'three.csv','csv','text/csv','document',1,'local','3','sales','sales_order_export',NULL,NULL,10,1,0),
                (4,'four.txt','txt','text/plain','document',1,'local','4','sales','sales_order',101,'REAL-101',10,1,0),
                (5,'denied.txt','txt','text/plain','document',1,'local','5','sales','sales_order',102,'REAL-102',10,1,0),
                (6,'tenant.txt','txt','text/plain','document',1,'local','6',NULL,NULL,NULL,NULL,20,1,0),
                (7,'platform.txt','txt','text/plain','document',1,'local','7',NULL,NULL,NULL,NULL,NULL,1,0),
                (8,'other-owner.txt','txt','text/plain','document',1,'local','8',NULL,NULL,NULL,NULL,10,77,0),
                (9,'deleted.txt','txt','text/plain','document',1,'local','9',NULL,NULL,NULL,NULL,10,1,1),
                (10,'partial.txt','txt','text/plain','document',1,'local','10',NULL,'sales_order',102,NULL,10,1,0),
                (11,'id-only.txt','txt','text/plain','document',1,'local','11',NULL,NULL,102,NULL,10,1,0),
                (12,'type-only.csv','csv','text/csv','document',1,'local','12',NULL,'sales_order_export',NULL,NULL,10,1,0),
                (13,'number-only.txt','txt','text/plain','document',1,'local','13',NULL,NULL,NULL,'REPORT-13',10,1,0),
                (14,'avatar.png','png','image/png','image',1,'local','14','system','sys_user',1,NULL,10,1,0),
                (15,'other-avatar.png','png','image/png','image',1,'local','15','system','sys_user',77,NULL,10,1,0),
                (16,'missing-resource.txt','txt','text/plain','document',1,'local','16','sales','missing_type',1,NULL,10,1,0)
                """);
        }

        var registry = mock(DataResourceRegistry.class);
        var fileMetadata = DataResourceMetadata.builder()
            .code("system.file")
            .labelKey("文件")
            .tableName("sys_file")
            .entityType(SysFileDO.class)
            .ownerColumn("created_by")
            .build();
        when(registry.findByTableName("sys_file")).thenReturn(Optional.of(fileMetadata));
        when(registry.tableNames()).thenReturn(Set.of("sys_file"));
        runtime = mock(DataScopeRuntimeProvider.class);
        when(runtime.listAssignments(eq("system.file"), any())).thenReturn(
            List.of(new DataScopeAssignment(DataScopeType.ALL, List.of(), null)));
        var interceptors = new MybatisPlusInterceptor();
        interceptors.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantLineScopeHandler(new TenantIgnoreTableRegistry(List.of()))));
        interceptors.addInnerInterceptor(
            new DataScopeInnerInterceptor(registry, new DataScopeCompiler(runtime, mock(ResourceFilterCompiler.class))));
        interceptors.addInnerInterceptor(new PaginationInnerInterceptor(DbType.H2));

        var configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.setEnvironment(new Environment("file-test", new JdbcTransactionFactory(), source));
        configuration.addInterceptor(interceptors);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, ""), SysFileDO.class);
        try (var xml = getClass().getResourceAsStream("/mapper/system/SysFileMapper.xml")) {
            new XMLMapperBuilder(xml, configuration, "mapper/system/SysFileMapper.xml",
                configuration.getSqlFragments()).parse();
        }

        factory = new SqlSessionFactoryBuilder().build(configuration);
        session = factory.openSession(true);
        mapper = session.getMapper(SysFileMapper.class);
        repository = new SysFileRepositoryImpl(mapper, new SysFileAssemblerImpl());

        WorkspaceTestSupport.bindUser(UserContext.ofSystem());
        WorkspaceTestSupport.enter(10L);
        DataScopeContextHolder.set(DataScopeContext.scoped());
    }

    @AfterEach
    void clear() {
        if (session != null) {
            session.close();
        }
        UserContextHolder.clear();
        DataScopeContextHolder.clear();
    }

    @Test
    void validatesFileSourceBeforeParsingTheQuery() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var query = new SysFileQueryDTO();
            for (String code : List.of("", "sales", "sales:order")) {
                query.setBusinessSource(code);
                assertThat(validator.validateProperty(query, "businessSource")).isEmpty();
            }
            for (String code : List.of(" :order", "sales: ", "sales:order:extra", ":order")) {
                query.setBusinessSource(code);
                assertThat(validator.validateProperty(query, "businessSource")).singleElement()
                    .extracting(violation -> violation.getMessageTemplate()).isEqualTo("{file.validation.source.invalid}");
            }
        }
    }

    @Test
    void managementListsTenantFilesWithoutBusinessTablesOrCreatorGates() {
        var result = mapper.selectFilePage(new Page<>(1, 20), new SysFileQueryDTO(), null, 10L);
        assertThat(result.getRecords()).extracting(SysFileDO::getId)
            .containsExactlyInAnyOrder(1L, 2L, 3L, 4L, 5L, 8L, 10L, 11L, 12L, 13L, 14L, 15L, 16L);
        assertThat(result.getTotal()).isEqualTo(13);
        var overview = mapper.selectOverview(10L);
        assertThat(overview).hasSize(2);
        assertThat(overview.stream().mapToLong(group -> group.count()).sum()).isEqualTo(13);
        assertThat(overview.stream().mapToLong(group -> group.sizeBytes()).sum()).isEqualTo(13);
    }

    @Test
    void ordinaryRequestMatchesEveryVisibleFilterAndKeywordDoesNotBypassPermissions() throws SQLException {
        try (Statement sql = session.getConnection().createStatement()) {
            sql.executeUpdate("UPDATE sys_file SET storage_code = 'rustfs' WHERE id = 3");
        }
        var query = JsonMapper.builder().build().readValue("""
            {
              "keyword": "THREE", "fileType": "document",
              "businessSource": "sales:sales_order_export", "storageCode": "rustfs",
              "pageNo": 1, "pageSize": 20
            }
            """, SysFileQueryDTO.class);

        var result = repository.findPage(query);
        assertThat(result.data()).extracting(SysFileVO::getId).containsExactly(3L);
        assertThat(result.data().getFirst().getStorageCode()).isEqualTo("rustfs");
        assertThat(result.total()).isEqualTo(1);

        query.setKeyword("THREE");
        query.setStorageCode("local");
        assertThat(repository.findPage(query).data()).isEmpty();

        query.setKeyword("REPORT-13");
        query.setBusinessSource("");
        query.setStorageCode("");
        assertThat(repository.findPage(query).data()).extracting(SysFileVO::getId)
            .containsExactly(13L);

        query.setKeyword("");
        query.setFileType("image");
        assertThat(repository.findPage(query).data()).extracting(SysFileVO::getId)
            .containsExactlyInAnyOrder(14L, 15L);

        query.setFileType("");
        query.setKeyword("REAL-101");
        assertThat(repository.findPage(query).data()).extracting(SysFileVO::getId)
            .containsExactly(4L);
        query.setKeyword("REAL-102");
        assertThat(repository.findPage(query).data()).extracting(SysFileVO::getId).containsExactly(5L);
    }

    @Test
    void ordinaryPaginationUsesCreationTimeDescending() throws SQLException {
        try (Statement sql = session.getConnection().createStatement()) {
            sql.executeUpdate("""
                UPDATE sys_file SET created_at = TIMESTAMP '2026-10-09 10:00:00' WHERE id = 3
                """);
            sql.executeUpdate("""
                UPDATE sys_file SET business_module = 'sales', created_at = TIMESTAMP '2026-10-08 10:00:00' WHERE id = 12
                """);
        }
        var query = new SysFileQueryDTO();
        query.setBusinessSource("sales:sales_order_export");
        query.setPageSize(1);

        var firstPage = repository.findPage(query);
        assertThat(firstPage.data()).extracting(SysFileVO::getId).containsExactly(3L);
        assertThat(firstPage.total()).isEqualTo(2);
        assertThat(firstPage.totalPages()).isEqualTo(2);

        query.setPageNo(2);
        var secondPage = repository.findPage(query);
        assertThat(secondPage.pageNo()).isEqualTo(2);
        assertThat(secondPage.data()).extracting(SysFileVO::getId).containsExactly(12L);
    }

    @Test
    void overviewSeparatesStoragesWithoutCountingInaccessibleOrDeletedFiles() throws SQLException {
        try (Statement sql = session.getConnection().createStatement()) {
            sql.executeUpdate("UPDATE sys_file SET storage_code = 'rustfs', size_bytes = 1024 WHERE id = 1");
            sql.executeUpdate("UPDATE sys_file SET storage_code = 'rustfs', size_bytes = 2048 WHERE id = 14");
            sql.executeUpdate("""
                UPDATE sys_file SET storage_code = 'rustfs', size_bytes = 10000
                WHERE id IN (6, 7, 9)
                """);
        }

        var overview = mapper.selectOverview(10L);

        assertThat(overview).extracting(SysFileOverviewVO::fileType, SysFileOverviewVO::storageCode,
                SysFileOverviewVO::count, SysFileOverviewVO::sizeBytes)
            .containsExactlyInAnyOrder(tuple("document", "local", 10L, 10L),
                tuple("document", "rustfs", 1L, 1024L), tuple("image", "local", 1L, 1L),
                tuple("image", "rustfs", 1L, 2048L));

        WorkspaceTestSupport.enter(30L);
        assertThat(mapper.selectOverview(30L)).isEmpty();
    }

    @Test
    void businessOptionsComeFromExistingRowsWithoutRegistration() {
        assertThat(repository.findBusinessSources())
            .containsExactly("sales", "sales:missing_type", "sales:sales_order", "sales:sales_order_export", "system:sys_user");
    }

    @Test
    void sourceFilterSeparatesModulesSharingOneType() throws SQLException {
        try (Statement sql = session.getConnection().createStatement()) {
            sql.executeUpdate("UPDATE sys_file SET business_module = 'purchase' WHERE id = 5");
        }
        var query = new SysFileQueryDTO();
        query.setPageSize(20);

        query.setBusinessSource("sales:sales_order");
        assertThat(repository.findPage(query).data()).extracting(SysFileVO::getId).containsExactly(4L);
        query.setBusinessSource("purchase:sales_order");
        assertThat(repository.findPage(query).data()).extracting(SysFileVO::getId).containsExactly(5L);
        query.setBusinessSource("sales");
        assertThat(repository.findPage(query).data()).extracting(SysFileVO::getId).containsExactly(2L);
    }

    @Test
    void fileResourceRulesStillApplyToListDetailAndOptions() throws SQLException {
        try (Statement sql = session.getConnection().createStatement()) {
            sql.executeUpdate("UPDATE sys_file SET business_module = 'sales', business_type = 'other_creator_only' WHERE id = 8");
        }
        when(runtime.listAssignments(eq("system.file"), any())).thenReturn(
            List.of(new DataScopeAssignment(DataScopeType.SELF, List.of(), null)));
        var query = new SysFileQueryDTO();
        query.setPageSize(20);

        assertThat(repository.findPage(query).data()).extracting(SysFileVO::getId).doesNotContain(8L);
        assertThat(repository.findById(8L)).isNull();
        assertThat(repository.findOverview().stream().mapToLong(SysFileOverviewVO::count).sum()).isEqualTo(12);
        assertThat(repository.findBusinessSources())
            .doesNotContain("sales:other_creator_only");
    }

    @Test
    void businessLookupsAndDeletionLocksIncludeModuleAndTenant() throws SQLException {
        try (Statement sql = session.getConnection().createStatement()) {
            sql.executeUpdate("UPDATE sys_file SET business_module = 'purchase' WHERE id = 5");
            sql.executeUpdate("UPDATE sys_file SET business_id = 101 WHERE id = 5");
            sql.executeUpdate("UPDATE sys_file SET business_module = 'sales', "
                + "business_type = 'sales_order', business_id = 101 WHERE id = 6");
        }

        assertThat(repository.findByBusiness("sales", "sales_order", 101L)).extracting(SysFileVO::getId).containsExactly(4L);
        assertThat(repository.findBusinessFiles("sales", "sales_order", List.of(101L)))
            .extracting(file -> file.getId()).containsExactly(4L);
    }

    @Test
    void platformScopeDoesNotIncludeTenantFiles() {
        WorkspaceTestSupport.enter(null);
        var result = mapper.selectFilePage(new Page<>(1, 20), new SysFileQueryDTO(), null, null);
        assertThat(result.getRecords()).extracting(SysFileDO::getId).containsExactly(7L);
    }

    @Test
    void cleanupSelectsOnlyDeletedRowsAndStaleBindingCannotRecreateThem() {
        var deleted = DataScopeContextHolder.callUnscoped(() -> mapper.selectDeletedBatch(0, 100));
        assertThat(deleted).extracting(SysFileDO::getId).containsExactly(9L);
        SysFileDO binding = new SysFileDO();
        binding.setId(9L);
        binding.setVersion(0);
        binding.setBusinessType("sales_order");
        binding.setBusinessId(101L);
        assertThat(DataScopeContextHolder.callUnscoped(() -> mapper.updateBinding(binding))).isZero();
        assertThat(DataScopeContextHolder.callUnscoped(() -> mapper.selectDeletedBatch(0, 100))).hasSize(1);
    }

    @Test
    void ordinaryFilePageIsNotRegisteredAsAnAdvancedFilterTable() throws Exception {
        var controller = new SysFileController(mock(SysFileService.class));
        var mappings = mock(RequestMappingHandlerMapping.class);
        var page = new HandlerMethod(controller, SysFileController.class.getMethod("page", SysFileQueryDTO.class));
        when(mappings.getHandlerMethods()).thenReturn(Map.of(RequestMappingInfo.paths("/sys/file/page").build(), page));
        var beans = new DefaultListableBeanFactory();
        beans.registerSingleton("mappings", mappings);
        beans.registerSingleton("factory", factory);
        var tables = new FilterableTableRegistry(beans.getBeanProvider(RequestMappingHandlerMapping.class));
        tables.afterSingletonsInstantiated();
        assertThat(tables.list()).isEmpty();
        var statements = new FilterStatementRegistry(beans.getBeanProvider(SqlSessionFactory.class), tables);
        statements.afterSingletonsInstantiated();
    }
}
