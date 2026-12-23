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

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UuidTypeHandler;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableDefinition;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableRegistry;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterStatementRegistry;
import cn.zclabs.panova.modules.sales.controller.SalesOrderController;
import cn.zclabs.panova.modules.system.controller.SysPlatformUserController;
import cn.zclabs.panova.modules.system.controller.SysUserController;
import org.apache.commons.lang3.StringUtils;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.type.InstantTypeHandler;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.core.io.Resource;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 从真实 Controller、Mapper XML 和运行时注册表导出字段目录，不连接数据库
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-07
 */
class CatalogBaselineExportTest {

    /**
     * 首次创建基线或导出改动后目录的显式开关
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static final String EXPORT_SWITCH = "PANOVA_TABLE_FILTER_CATALOG_EXPORT";
    /**
     * 改动前的目录基线，可通过 {@code PANOVA_TABLE_FILTER_CATALOG_DIR} 覆盖目录，创建后不得覆盖
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static final String BASELINE = "table-filter-catalog-baseline.md";
    /**
     * 改动后的目录输出
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static final String AFTER = "table-filter-catalog-after.md";

    /**
     * 首次运行创建基线，后续运行与基线比较
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    @Test
    void exportOrCompareRuntimeCatalog() throws Exception {
        String customDir = System.getenv("PANOVA_TABLE_FILTER_CATALOG_DIR");
        Path outputRoot = StringUtils.isNotBlank(customDir)
            ? Path.of(customDir)
            : Path.of(repositoryRoot().toString(), "panova-boot-bootstrap/build/table-filter-catalog");
        Path baseline = Path.of(outputRoot.toString(), BASELINE);
        boolean export = "true".equalsIgnoreCase(System.getenv(EXPORT_SWITCH));
        Assumptions.assumeTrue(export || Files.exists(baseline),
            "首次导出须显式设置 PANOVA_TABLE_FILTER_CATALOG_EXPORT=true");

        FilterableTableRegistry registry = registry();
        List<FilterableTableDefinition> tables = registry.list();
        assertEquals(3, tables.size(), "目录必须覆盖当前 3 个 tableKey");
        String catalog = markdown(tables);
        if (export && !Files.exists(baseline)) {
            Files.createDirectories(baseline.getParent());
            Files.writeString(baseline, catalog, StandardOpenOption.CREATE_NEW);
            return;
        }
        if (export) {
            Files.writeString(Path.of(outputRoot.toString(), AFTER), catalog,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        }
        assertEquals(Files.readString(baseline), catalog, "当前字段目录与改动前基线不一致");
    }

    /**
     * 用真实接口与 XML 组装注册表，任何数据库连接都会失败
     *
     * @return {@link FilterableTableRegistry} 已完成扫描的注册表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static FilterableTableRegistry registry() throws Exception {
        RequestMappingHandlerMapping mapping = new RequestMappingHandlerMapping();
        mapping.setApplicationContext(new StaticApplicationContext());
        for (Class<?> controller : List.of(
            SysUserController.class, SysPlatformUserController.class, SalesOrderController.class)) {
            var constructor = controller.getDeclaredConstructors()[0];
            Object instance = constructor.newInstance(Arrays.stream(constructor.getParameterTypes())
                .map(type -> mock(type)).toArray());
            for (var method : controller.getDeclaredMethods()) {
                if (!method.isBridge() && !method.isSynthetic()
                    && method.getAnnotationsByType(cn.zclabs.panova.infrastructure.tablefilter.FilterableTable.class).length > 0) {
                    mapping.registerMapping(RequestMappingInfo
                        .paths("/catalog-baseline/" + controller.getSimpleName() + "/" + method.getName())
                        .methods(RequestMethod.POST).build(), instance, method);
                }
            }
        }

        StaticListableBeanFactory beans = new StaticListableBeanFactory(new HashMap<>());
        beans.addBean("mapping", mapping);
        FilterableTableRegistry registry = new FilterableTableRegistry(
            beans.getBeanProvider(RequestMappingHandlerMapping.class));

        DataSource noDatabase = mock(DataSource.class);
        when(noDatabase.getConnection()).thenThrow(new AssertionError("目录导出不得连接数据库"));
        MybatisSqlSessionFactoryBean factoryBean = new MybatisSqlSessionFactoryBean();
        factoryBean.setDataSource(noDatabase);
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        factoryBean.setConfiguration(configuration);
        factoryBean.setTypeHandlers(new UuidTypeHandler(), new InstantTypeHandler());
        Resource[] mapperLocations = Stream.of(
                mapping.getApplicationContext().getResources("classpath*:mapper/system/SysUserMapper.xml"),
                mapping.getApplicationContext().getResources("classpath*:mapper/sales/SalesOrderMapper.xml"))
            .flatMap(Arrays::stream).toArray(Resource[]::new);
        assertEquals(2, mapperLocations.length, "业务 Mapper XML 必须完整装载");
        factoryBean.setMapperLocations(mapperLocations);
        beans.addBean("factory", factoryBean.getObject());
        registry.afterSingletonsInstantiated();
        new FilterStatementRegistry(beans.getBeanProvider(SqlSessionFactory.class), registry).afterSingletonsInstantiated();
        return registry;
    }

    /**
     * 按 tableKey 和 fieldKey 排序生成可逐项比较的目录
     *
     * @param tables 运行时注册的全部表格
     * @return {@link String} 字段目录 Markdown
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static String markdown(List<FilterableTableDefinition> tables) {
        List<String> rows = tables.stream()
            .flatMap(table -> table.fields().stream().map(field ->
                new Row(table.tableKey(), field.fieldKey(), field.submitTarget().name(), field.sortable())))
            .sorted(Comparator.comparing(Row::tableKey).thenComparing(Row::fieldKey))
            .map(row -> "| %s | %s | %s | %s |".formatted(
                row.tableKey(), row.fieldKey(), row.submitTarget(), row.sortable()))
            .toList();
        assertFalse(rows.isEmpty(), "字段目录不能为空");
        assertTrue(rows.size() >= tables.size(), "每个 tableKey 至少应有一个字段");
        return "# 表格筛选字段目录基线\n\n"
            + "由运行时注册表在离线测试中导出，字段按 tableKey、fieldKey 排序。\n\n"
            + "| tableKey | fieldKey | submitTarget | sortable |\n"
            + "|---|---|---|---|\n"
            + String.join("\n", rows) + "\n";
    }

    /**
     * 定位当前测试所在的仓库根目录
     *
     * @return {@link Path} 仓库根目录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static Path repositoryRoot() throws IOException {
        Path path = Path.of("").toAbsolutePath();
        while (path != null && !Files.isRegularFile(Path.of(path.toString(), "settings.gradle.kts"))) {
            path = path.getParent();
        }
        if (path == null) {
            throw new IOException("找不到 panova-boot 根目录");
        }
        return path;
    }

    /**
     * 一项字段目录记录
     *
     * @param tableKey 表格标识
     * @param fieldKey 字段标识
     * @param submitTarget 提交位置
     * @param sortable 是否允许排序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private record Row(String tableKey, String fieldKey, String submitTarget, boolean sortable) {
    }
}
