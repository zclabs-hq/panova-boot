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

package cn.zclabs.panova.bootstrap.tablefilter;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.filter.TableSort;
import cn.zclabs.panova.infrastructure.tablefilter.FilterColumnInnerInterceptor;
import cn.zclabs.panova.infrastructure.tablefilter.FilterFieldPlaceholder;
import cn.zclabs.panova.infrastructure.tablefilter.TableFilterSql;
import cn.zclabs.panova.infrastructure.tablefilter.compile.EffectiveFilterField;
import cn.zclabs.panova.infrastructure.tablefilter.compile.FilterFieldConfigProvider;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterLimitProvider;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterFieldDefinition;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterStatementRegistry;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableRegistry;
import cn.zclabs.panova.modules.sales.domain.constants.SalesTableKeys;
import cn.zclabs.panova.modules.sales.application.assembler.SalesOrderAssembler;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderQueryDTO;
import cn.zclabs.panova.modules.sales.application.service.SalesOrderService;
import cn.zclabs.panova.modules.sales.controller.SalesOrderController;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.modules.sales.infrastructure.exports.SalesOrderExporter;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.dataobject.SalesOrderDO;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.mapper.SalesOrderMapper;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.repository.SalesOrderRepositoryImpl;
import java.util.Objects;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.type.InstantTypeHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

/**
 * 用销售订单实际声明和 Mapper SQL 验证服务端筛选、排序与分页，只访问 H2 内存库
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-07
 */
class BusinessTableFilterIntegrationTest {

    /** 真实字段目录与 SQL 语句目录 */
    private static FilterableTableRegistry tables;

    /** 实际编译器；字段配置和页面权限由测试替身提供 */
    private static TableFilterCompiler compiler;

    /** 加载真实销售订单 XML 的 Mapper */
    private static SalesOrderMapper mapper;

    /**
     * 装配实际 Controller、DTO、Mapper XML 和拦截器，并建立隔离数据
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @BeforeAll
    static void initialize() throws Exception {
        // 1. 建立独立的销售订单表和测试数据，覆盖类型、时间、排序及状态差异
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
            "jdbc:h2:mem:sales-table-filter;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("""
            CREATE TABLE sls_order (
                id BIGINT PRIMARY KEY, org_id BIGINT, dept_id BIGINT,
                bill_no VARCHAR(64), bill_type VARCHAR(32), amount DECIMAL(18,2), remark VARCHAR(128),
                status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
                approval_submitted BOOLEAN DEFAULT FALSE,
                ext_fields VARCHAR(4000) NOT NULL DEFAULT '{}',
                tenant_id BIGINT, created_at TIMESTAMP WITH TIME ZONE, created_by BIGINT,
                created_by_name VARCHAR(64), updated_at TIMESTAMP WITH TIME ZONE,
                updated_by BIGINT, updated_by_name VARCHAR(64), version INT, deleted SMALLINT
            )
            """);
        jdbc.execute("""
            INSERT INTO sls_order (id, org_id, dept_id, bill_no, bill_type, tenant_id, created_at, version, deleted)
            VALUES
                (1, 10, 100, 'SO-Z', 'STANDARD', 88, '2026-09-24 00:00:00+00', 0, 0),
                (2, 10, 100, 'SO-A', 'SAMPLE', 88, '2026-09-25 00:00:00+00', 0, 0),
                (3, 10, 100, 'SO-B', 'STANDARD', 88, '2026-09-24 00:00:00+00', 0, 0),
                (4, 10, 100, 'SO-X', 'STANDARD', 88, '2026-09-22 00:00:00+00', 0, 0)
            """);
        jdbc.execute("UPDATE sls_order SET status = 'PENDING' WHERE id = 2");

        // 2. 从实际控制器的声明建立表格目录，控制器依赖使用测试替身
        RequestMappingHandlerMapping mapping = new RequestMappingHandlerMapping();
        mapping.setApplicationContext(new StaticApplicationContext());
        var constructor = SalesOrderController.class.getDeclaredConstructors()[0];
        Object controller = constructor.newInstance(Arrays.stream(constructor.getParameterTypes())
            .map(Mockito::mock).toArray());
        for (var method : SalesOrderController.class.getDeclaredMethods()) {
            if (!method.isBridge() && !method.isSynthetic()
                && method.getAnnotationsByType(cn.zclabs.panova.infrastructure.tablefilter.FilterableTable.class).length > 0) {
                mapping.registerMapping(RequestMappingInfo.paths("/catalog-sales/" + method.getName())
                    .methods(RequestMethod.POST).build(), controller, method);
            }
        }

        // 3. 加载实际 Mapper XML，按字段替换、分页的顺序装配拦截器
        StaticListableBeanFactory beans = new StaticListableBeanFactory(new HashMap<>());
        beans.addBean("mapping", mapping);
        tables = new FilterableTableRegistry(beans.getBeanProvider(RequestMappingHandlerMapping.class));
        FilterFieldPlaceholder placeholder = new FilterFieldPlaceholder();
        FilterStatementRegistry statements = new FilterStatementRegistry(
            beans.getBeanProvider(SqlSessionFactory.class), tables);
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new FilterColumnInnerInterceptor(statements, placeholder));
        interceptor.addInnerInterceptor(new PaginationInnerInterceptor(DbType.H2));
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        MybatisSqlSessionFactoryBean factoryBean = new MybatisSqlSessionFactoryBean();
        factoryBean.setDataSource(dataSource);
        factoryBean.setConfiguration(configuration);
        factoryBean.setPlugins(interceptor);
        factoryBean.setTypeHandlers(new InstantTypeHandler());
        factoryBean.setMapperLocations(Objects.requireNonNull(mapping.getApplicationContext())
            .getResources("classpath*:mapper/sales/SalesOrderMapper.xml"));
        SqlSessionFactory factory = Objects.requireNonNull(factoryBean.getObject());
        beans.addBean("factory", factory);
        tables.afterSingletonsInstantiated();
        statements.afterSingletonsInstantiated();
        assertEquals(1, tables.list().size());
        assertEquals(SalesOrderQueryDTO.class, tables.require(SalesTableKeys.ORDER).queryDtoType());
        // SqlSessionTemplate 自行管理会话，不支持手动关闭
        @SuppressWarnings("resource")
        var session = new SqlSessionTemplate(factory);
        mapper = session.getMapper(SalesOrderMapper.class);

        // 4. 仅替换页面权限和字段配置的读取，筛选编译使用实际实现
        FilterableTableRegistry accessible = spy(tables);
        doAnswer(call -> tables.require(call.getArgument(0))).when(accessible).requireAccessible(anyString());
        doAnswer(_ -> tables.require(SalesTableKeys.ORDER)).when(accessible).requireAccessibleByQueryType(any());
        FilterFieldConfigProvider fields = mock(FilterFieldConfigProvider.class);
        when(fields.listFields(anyString())).thenAnswer(call -> tables.require(call.getArgument(0)).fields().stream()
            .filter(FilterFieldDefinition::advancedFilterable)
            .collect(Collectors.toMap(FilterFieldDefinition::fieldKey,
                spec -> new EffectiveFilterField(spec, spec.operators(), spec.submitTarget(), false))));
        compiler = new TableFilterCompiler(accessible, placeholder,
            beans.getBeanProvider(TableFilterLimitProvider.class),
            fields);
    }

    /**
     * 筛选应影响真实分页 SQL 和总数，未命中时总数为零
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @Test
    void filterControlsRowsAndPaginationCount() {
        SalesOrderQueryDTO matching = query(2);
        matching.setFilter(group(rule("billType", "STANDARD")));
        IPage<SalesOrderDO> firstPage = page(matching);
        assertEquals(3L, firstPage.getTotal());
        assertEquals(List.of(3L, 1L), ids(firstPage));

        SalesOrderQueryDTO missing = query(2);
        missing.setFilter(group(rule("billType", "MISSING")));
        IPage<SalesOrderDO> noRows = page(missing);
        assertEquals(0L, noRows.getTotal());
        assertEquals(List.of(), ids(noRows));
    }

    /**
     * 显式单据号排序和默认创建时间、主键排序都由服务端执行
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @Test
    void explicitAndDefaultSortingUseRegisteredColumns() {
        SalesOrderQueryDTO sorted = query(3);
        sorted.setFilter(group(rule("billType", "STANDARD")));
        sorted.setSorting(List.of(new TableSort("billNo", TableSort.Direction.ASC)));
        assertEquals(List.of(3L, 4L, 1L), ids(page(sorted)));

        SalesOrderQueryDTO defaultSort = query(3);
        defaultSort.setFilter(group(rule("billType", "STANDARD")));
        assertEquals(List.of(3L, 1L, 4L), ids(page(defaultSort)));
    }

    /**
     * 导出计数和有限的 ID 清单沿用列表筛选，清单也沿用显式排序
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @Test
    void exportIdsAndCountUseTheSameFiltersAsTheList() {
        var repository = new SalesOrderRepositoryImpl(mapper, mock(SalesOrderAssembler.class), compiler);
        var query = query(3);
        query.setFilter(group(rule("billType", "STANDARD")));
        query.setSorting(List.of(new TableSort("billNo", TableSort.Direction.ASC)));

        assertEquals(page(query).getTotal(), repository.countMatching(query));
        assertEquals(List.of(3L, 4L), repository.findMatchingIds(query, 2));

        var exporter = new SalesOrderExporter(mock(SalesOrderService.class), repository, FieldPermissionAuthorizer.ALLOW_ALL);
        var filters = Map.<String, Object>of("billType", "STANDARD");
        assertEquals(3L, exporter.count(filters));
        assertEquals(List.of(3L, 1L, 4L), exporter.listIds(filters, 3));
        var error = assertThrows(BizException.class, () -> exporter.listIds(filters, 2));
        assertEquals("export.range.invalid", error.getMessageKey());
    }

    /**
     * 列表返回业务状态，行操作按它决定能否编辑、删除和提交审批
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @Test
    void pageReturnsBusinessStatus() {
        SalesOrderQueryDTO query = query(10);
        query.setFilter(group(rule("billNo", "SO-A")));
        assertEquals(List.of("PENDING"), page(query).getRecords().stream().map(SalesOrderDO::getStatus).toList());
    }

    /**
     * 恶意字段值只能作为绑定值，不能把条件放宽成全表查询
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @Test
    void filterValueCannotChangeWhereSemantics() {
        String injected = "SO-B' OR 1=1 --";
        SalesOrderQueryDTO query = query(10);
        query.setFilter(group(rule("billNo", injected)));
        TableFilterSql filterSql = compiler.compile(query);
        assertFalse(filterSql.getWhere().contains(injected));
        assertEquals(0L, mapper.selectAdvancedPage(new Page<>(1, 10), query, filterSql).getTotal());
    }

    /**
     * 使用完整编译结果和实际 Mapper 执行一次分页
     *
     * @param query 分页及筛选条件
     * @return {@link IPage} 数据库分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static IPage<SalesOrderDO> page(SalesOrderQueryDTO query) {
        return mapper.selectAdvancedPage(new Page<>(query.normalizedPageNo(), query.normalizedPageSize()),
            query, compiler.compile(query));
    }

    /**
     * 构造不依赖前端页面状态的分页请求
     *
     * @param pageSize 每页条数
     * @return {@link SalesOrderQueryDTO} 请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static SalesOrderQueryDTO query(int pageSize) {
        SalesOrderQueryDTO query = new SalesOrderQueryDTO();
        query.setPageNo(1);
        query.setPageSize(pageSize);
        return query;
    }

    /**
     * 按原始对象取主键，避免展示转换影响 SQL 验证
     *
     * @param page 数据库分页结果
     * @return {@link List} 按查询顺序排列的主键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static List<Long> ids(IPage<SalesOrderDO> page) {
        return page.getRecords().stream().map(SalesOrderDO::getId).toList();
    }

    /**
     * 包装单条高级筛选规则
     *
     * @param rule 筛选规则
     * @return {@link FilterExpression.Group} 筛选分组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static FilterExpression.Group group(FilterExpression.Rule rule) {
        FilterExpression.Group group = new FilterExpression.Group();
        group.setLogic(FilterExpression.Logic.AND);
        group.setChildren(List.of(rule));
        return group;
    }

    /**
     * 构造等值筛选规则，交给真实编译器生成 SQL
     *
     * @param field 字段标识
     * @param value 字段值
     * @return {@link FilterExpression.Rule} 筛选规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static FilterExpression.Rule rule(String field, String value) {
        FilterExpression.Rule rule = new FilterExpression.Rule();
        rule.setFieldKey(field);
        rule.setOperator(FilterOperator.EQ);
        rule.setValue(value);
        return rule;
    }
}
