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

package cn.zclabs.panova.infrastructure.tablefilter;

import cn.zclabs.panova.infrastructure.tablefilter.compile.FilterFieldConfigProvider;
import cn.zclabs.panova.infrastructure.tablefilter.compile.ResourceFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterLimitProvider;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterStatementRegistry;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableRegistry;
import org.apache.ibatis.session.SqlSessionFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * 表格筛选基础设施装配
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Configuration
public class TableFilterConfiguration {

    /**
     * 注册 Controller 字段目录
     *
     * @param handlerMappings 延迟解析的 MVC 映射
     * @return {@link FilterableTableRegistry} 表格目录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    @Bean
    public FilterableTableRegistry filterableTableRegistry(ObjectProvider<RequestMappingHandlerMapping> handlerMappings) {
        return new FilterableTableRegistry(handlerMappings);
    }

    /**
     * 注册 Mapper SQL 字段映射
     *
     * @param factories SQL 会话工厂
     * @param tables    表格目录
     * @return {@link FilterStatementRegistry} SQL 注册表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    @Bean
    public FilterStatementRegistry filterStatementRegistry(
        ObjectProvider<SqlSessionFactory> factories,
        FilterableTableRegistry tables) {
        return new FilterStatementRegistry(factories, tables);
    }

    /**
     * 注册当前进程的字段占位符生成器
     *
     * @return {@link FilterFieldPlaceholder} 字段占位符生成器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    @Bean
    public FilterFieldPlaceholder filterFieldPlaceholder() {
        return new FilterFieldPlaceholder();
    }

    /**
     * 装配页面筛选表达式编译器
     *
     * @param tableQueryRegistry        表格身份与字段目录
     * @param tableRootAliasPlaceholder 字段占位符生成器
     * @param runtimeFieldProvider      当前开放的字段及生效配置
     * @param limitProvider             可选的编译上限提供者；无实现时使用代码默认值
     * @return {@link TableFilterCompiler} 筛选编译器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    @Bean
    public TableFilterCompiler tableFilterCompiler(FilterableTableRegistry tableQueryRegistry,
                                                   FilterFieldPlaceholder tableRootAliasPlaceholder,
                                                   FilterFieldConfigProvider runtimeFieldProvider,
                                                   ObjectProvider<TableFilterLimitProvider> limitProvider) {
        return new TableFilterCompiler(tableQueryRegistry, tableRootAliasPlaceholder, limitProvider, runtimeFieldProvider);
    }

    /**
     * 装配资源授权筛选编译器
     *
     * @param limitProvider 可选的编译上限提供者；无实现时使用代码默认值
     * @return {@link ResourceFilterCompiler} 授权筛选编译器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    @Bean
    public ResourceFilterCompiler resourceFilterCompiler(ObjectProvider<TableFilterLimitProvider> limitProvider) {
        return new ResourceFilterCompiler(limitProvider);
    }
}
