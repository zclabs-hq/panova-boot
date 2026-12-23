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

package cn.zclabs.panova.modules.sales.infrastructure.exports;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.tablefilter.FilterColumnInnerInterceptor;
import cn.zclabs.panova.infrastructure.tablefilter.FilterFieldPlaceholder;
import cn.zclabs.panova.infrastructure.tablefilter.compile.EffectiveFilterField;
import cn.zclabs.panova.infrastructure.tablefilter.compile.FilterFieldConfigProvider;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterLimitProvider;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterFieldDefinition;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterStatementRegistry;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableRegistry;
import cn.zclabs.panova.modules.sales.application.assembler.SalesOrderAssembler;
import cn.zclabs.panova.modules.sales.application.service.SalesOrderService;
import cn.zclabs.panova.modules.sales.controller.SalesOrderController;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderVO;
import cn.zclabs.panova.modules.sales.domain.constants.SalesTableKeys;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.mapper.SalesOrderMapper;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.repository.SalesOrderRepositoryImpl;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportTimeFieldDTO;
import cn.zclabs.panova.modules.system.application.dto.exports.ExportDataTaskPayloadDTO;
import cn.zclabs.panova.modules.system.infrastructure.task.ExportDataTaskHandler;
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

import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

/**
 * 验证 {@link SalesOrderExporter} 的多语言示例和数据权限，并用 H2 检查时间范围与高级筛选条件组合后的查询结果
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
class SalesOrderExportDataTest {

    /** 使用 H2 数据库、实际 Mapper 和筛选条件编译器的销售订单导出器 */
    private static SalesOrderExporter exporter;

    @BeforeAll
    static void initialize() throws Exception {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
            "jdbc:h2:mem:sales-export-data;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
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
        // 按创建时间筛选时，id=1 恰好在起点，id=3 恰好在终点
        jdbc.execute("""
            INSERT INTO sls_order
                (id, org_id, dept_id, bill_no, bill_type, tenant_id, created_at, updated_at, version, deleted)
            VALUES
                (1, 10, 100, 'SO-START', 'STANDARD', 88, '2026-12-01 00:00:00+00', '2026-12-01 01:00:00+00', 0, 0),
                (2, 10, 100, 'SO-MID',   'SAMPLE',   88, '2026-12-02 12:00:00+00', '2026-12-05 10:00:00+00', 0, 0),
                (3, 10, 100, 'SO-END',   'STANDARD', 88, '2026-12-04 00:00:00+00', '2026-12-05 12:00:00+00', 0, 0),
                (4, 10, 100, 'SO-MATCH', 'STANDARD', 88, '2026-12-03 08:00:00+00', '2026-12-06 00:00:00+00', 0, 0)
            """);

        RequestMappingHandlerMapping mapping = new RequestMappingHandlerMapping();
        mapping.setApplicationContext(new StaticApplicationContext());
        var constructor = SalesOrderController.class.getDeclaredConstructors()[0];
        Object controller = constructor.newInstance(Arrays.stream(constructor.getParameterTypes())
            .map(Mockito::mock).toArray());
        for (var method : SalesOrderController.class.getDeclaredMethods()) {
            if (!method.isBridge() && !method.isSynthetic()
                && method.getAnnotationsByType(cn.zclabs.panova.infrastructure.tablefilter.FilterableTable.class).length > 0) {
                mapping.registerMapping(RequestMappingInfo.paths("/export-data-sales/" + method.getName())
                    .methods(RequestMethod.POST).build(), controller, method);
            }
        }

        StaticListableBeanFactory beans = new StaticListableBeanFactory(new HashMap<>());
        beans.addBean("mapping", mapping);
        FilterableTableRegistry tables = new FilterableTableRegistry(beans.getBeanProvider(RequestMappingHandlerMapping.class));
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

        @SuppressWarnings("resource")
        var session = new SqlSessionTemplate(factory);
        SalesOrderMapper mapper = session.getMapper(SalesOrderMapper.class);

        FilterableTableRegistry accessible = spy(tables);
        doAnswer(call -> tables.require(call.getArgument(0))).when(accessible).requireAccessible(anyString());
        doAnswer(_ -> tables.require(SalesTableKeys.ORDER)).when(accessible).requireAccessibleByQueryType(any());
        FilterFieldConfigProvider fields = mock(FilterFieldConfigProvider.class);
        when(fields.listFields(anyString())).thenAnswer(call -> tables.require(call.getArgument(0)).fields().stream()
            .filter(FilterFieldDefinition::advancedFilterable)
            .collect(Collectors.toMap(FilterFieldDefinition::fieldKey,
                spec -> new EffectiveFilterField(spec, spec.operators(), spec.submitTarget(), false))));
        TableFilterCompiler compiler = new TableFilterCompiler(accessible, placeholder,
            beans.getBeanProvider(TableFilterLimitProvider.class), fields);

        var repository = new SalesOrderRepositoryImpl(mapper, mock(SalesOrderAssembler.class), compiler);
        exporter = new SalesOrderExporter(mock(SalesOrderService.class), repository, FieldPermissionAuthorizer.ALLOW_ALL);
    }

    @Test
    void exposesLocalizedExamplesDatasetPermissionAndTimeFields() {
        assertThat(exporter.datasetPermission()).isEqualTo("sls:order:export-data");
        assertThat(exporter.timeFields()).extracting(ExportTimeFieldDTO::key)
            .containsExactly("createdAt", "updatedAt");

        SalesOrderVO zh = exporter.example(Locale.SIMPLIFIED_CHINESE);
        SalesOrderVO en = exporter.example(Locale.US);
        assertThat(zh.getOrgName()).isEqualTo("明川贸易");
        assertThat(en.getOrgName()).isEqualTo("Mingchuan Trading");
        assertThat(en.getRemark()).isNotEqualTo(zh.getRemark());
    }

    @Test
    void buildQueryDefaultsBlankTimeFieldToCreatedAt() {
        List<Instant> range = List.of(
            Instant.parse("2026-12-01T00:00:00Z"),
            Instant.parse("2026-12-04T00:00:00Z"));
        ExportDataTaskPayloadDTO payload = ExportDataTaskPayloadDTO.builder()
            .timeField(" ")
            .timeRange(range)
            .build();
        Map<String, Object> query = ExportDataTaskHandler.buildQuery(payload);

        assertThat(query).containsEntry("createdAt", range).doesNotContainKey("timeRange");
        assertThat(exporter.count(query)).isEqualTo(3L);
        assertThat(exporter.listIds(query, 3)).containsExactly(4L, 2L, 1L);
        assertThatThrownBy(() -> exporter.listIds(query, 2))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("export.range.invalid"));
    }

    @Test
    void combinesHalfOpenCreatedAtUpdatedAtAndSingleSidedRangesWithFilterExpression() {
        FilterExpression.Group standardFilter = eqFilter("billType", "STANDARD");
        Map<String, Object> createdQuery = Map.of(
            "filter", standardFilter,
            "createdAt", List.of(
                Instant.parse("2026-12-01T00:00:00Z"),
                Instant.parse("2026-12-04T00:00:00Z")));

        // 起点计入、终点不计入，再排除类型为 SAMPLE 的 id=2，只剩 id=1 和 id=4
        assertThat(exporter.count(createdQuery)).isEqualTo(2L);
        assertThat(exporter.listIds(createdQuery, 100)).containsExactly(4L, 1L);

        // 按更新时间筛选时只保留 12 月 5 日的 id=3 和 id=2，排除次日零点的 id=4
        Map<String, Object> updatedQuery = Map.of(
            "updatedAt", List.of(
                Instant.parse("2026-12-05T00:00:00Z"),
                Instant.parse("2026-12-06T00:00:00Z")));
        assertThat(exporter.count(updatedQuery)).isEqualTo(2L);
        assertThat(exporter.listIds(updatedQuery, 100)).containsExactly(3L, 2L);

        // 只传开始时间时，仅限制查询的起点
        Map<String, Object> singleStartQuery = Map.of(
            "createdAt", List.of(Instant.parse("2026-12-03T00:00:00Z")));
        assertThat(exporter.count(singleStartQuery)).isEqualTo(2L);
        assertThat(exporter.listIds(singleStartQuery, 100)).containsExactly(3L, 4L);

        // 时间范围超过两项或起止时间顺序有误时，查询应失败
        Map<String, Object> threeItemsQuery = Map.of(
            "createdAt", List.of(
                Instant.parse("2026-12-01T00:00:00Z"),
                Instant.parse("2026-12-02T00:00:00Z"),
                Instant.parse("2026-12-03T00:00:00Z")));
        assertThatThrownBy(() -> exporter.count(threeItemsQuery))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("common.time-range.invalid"));

        Map<String, Object> invertedQuery = Map.of(
            "updatedAt", List.of(
                Instant.parse("2026-12-05T00:00:00Z"),
                Instant.parse("2026-12-04T00:00:00Z")));
        assertThatThrownBy(() -> exporter.listIds(invertedQuery, 100))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("common.time-range.invalid"));
    }

    /**
     * 构造单字段等值筛选分组
     *
     * @param field 字段键
     * @param value 字段取值
     * @return {@link FilterExpression.Group} 筛选表达式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static FilterExpression.Group eqFilter(String field, String value) {
        FilterExpression.Rule rule = new FilterExpression.Rule();
        rule.setFieldKey(field);
        rule.setOperator(FilterOperator.EQ);
        rule.setValue(value);
        FilterExpression.Group group = new FilterExpression.Group();
        group.setLogic(FilterExpression.Logic.AND);
        group.setChildren(List.of(rule));
        return group;
    }
}
