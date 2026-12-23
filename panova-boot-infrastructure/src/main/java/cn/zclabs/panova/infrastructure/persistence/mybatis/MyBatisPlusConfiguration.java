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

import cn.zclabs.panova.infrastructure.datascope.DataScopeInnerInterceptor;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeCompiler;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.infrastructure.datascope.write.DataScopeWriteVerifyInnerInterceptor;
import cn.zclabs.panova.infrastructure.datascope.write.MapperDataScopeRowCounter;
import cn.zclabs.panova.infrastructure.datascope.write.persistence.DataScopeRowCountMapper;
import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTrackingContextInterceptor;
import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTrackingTableCatalog;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTableProvider;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTableRegistry;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantLineScopeHandler;
import cn.zclabs.panova.infrastructure.tablefilter.FilterColumnInnerInterceptor;
import cn.zclabs.panova.infrastructure.tablefilter.FilterFieldPlaceholder;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterStatementRegistry;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.autoconfigure.ConfigurationCustomizer;
import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.OptimisticLockerInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import lombok.RequiredArgsConstructor;
import org.apache.ibatis.session.LocalCacheScope;
import org.apache.ibatis.type.JdbcType;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

import java.util.UUID;

/**
 * 装配表格字段、租户、数据范围、写入复查、乐观锁、变更日志和分页拦截器
 * 分页必须最后执行，使列表与总数使用相同的租户条件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
@Configuration
@RequiredArgsConstructor
@EnableConfigurationProperties(MyBatisPaginationProperties.class)
public class MyBatisPlusConfiguration {

    private final MyBatisPaginationProperties myBatisPaginationProperties;

    /**
     * 注册租户行级隔离处理器：租户身份访问行级隔离表时，统一追加租户上下文中的租户条件
     *
     * @param tenantIgnoreTableRegistry 不追加租户条件的表
     * @return {@link TenantLineScopeHandler} 行级隔离处理器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    @Bean
    @ConditionalOnMissingBean
    public TenantLineScopeHandler tenantLineScopeHandler(TenantIgnoreTableRegistry tenantIgnoreTableRegistry) {
        return new TenantLineScopeHandler(tenantIgnoreTableRegistry);
    }

    /**
     * 创建租户忽略表清单，汇总 DO 上的 {@code @TenantIgnoreTable} 和各模块的 {@link TenantIgnoreTableProvider}
     *
     * @param providers 没有 DO 的表的声明方
     * @return {@link TenantIgnoreTableRegistry} 租户忽略表清单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    @Bean
    public TenantIgnoreTableRegistry tenantIgnoreTableRegistry(ObjectProvider<TenantIgnoreTableProvider> providers) {
        return new TenantIgnoreTableRegistry(providers.orderedStream().toList());
    }

    /**
     * 按规定顺序装配持久化拦截器链，写入复查位于数据范围拦截器之后，分页最后注册
     *
     * @param tenantLineScopeHandler     租户行级隔离处理器
     * @param statementRegistry          筛选 SQL 注册表
     * @param dataResourceRegistry       数据资源注册表
     * @param tableRootAliasPlaceholder  表格筛选字段占位符
     * @param dataScopeCompiler          数据范围编译器
     * @param changeTrackingTableCatalog 变更追踪表目录
     * @param rowCountMapper             写入复查计数 Mapper，首次复查时获取
     * @return {@link MybatisPlusInterceptor} 拦截器实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor(TenantLineScopeHandler tenantLineScopeHandler,
                                                         FilterStatementRegistry statementRegistry,
                                                         DataResourceRegistry dataResourceRegistry,
                                                         FilterFieldPlaceholder tableRootAliasPlaceholder,
                                                         @Lazy DataScopeCompiler dataScopeCompiler,
                                                         ChangeTrackingTableCatalog changeTrackingTableCatalog,
                                                         ObjectProvider<DataScopeRowCountMapper> rowCountMapper) {
        // 分页拦截器
        PaginationInnerInterceptor pagination = new PaginationInnerInterceptor(DbType.POSTGRE_SQL);
        pagination.setMaxLimit(myBatisPaginationProperties.getMaxLimit());
        pagination.setOverflow(myBatisPaginationProperties.isOverflowToFirstPage());

        // 创建拦截器链
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();

        // 1. 字段占位符必须先绑定为实际列，后续拦截器才能解析完整 SQL
        interceptor.addInnerInterceptor(new FilterColumnInnerInterceptor(statementRegistry, tableRootAliasPlaceholder));

        // 2. 租户行级隔离必须先于分页，否则 count(*) 等聚合 SQL 解析阶段拿不到 tenant_id 过滤
        interceptor.addInnerInterceptor(new TenantLineInnerInterceptor(tenantLineScopeHandler));

        // 3. 数据范围只在租户条件之后再 AND，禁止写成租户 OR 范围
        interceptor.addInnerInterceptor(new DataScopeInnerInterceptor(dataResourceRegistry, dataScopeCompiler));
        // 写入受控资源后在提交前按 WRITE 规则复查新值，业务代码无需手动调用
        interceptor.addInnerInterceptor(new DataScopeWriteVerifyInnerInterceptor(
            dataResourceRegistry, new MapperDataScopeRowCounter(rowCountMapper)));

        // 4. 乐观锁追加 version 条件
        interceptor.addInnerInterceptor(new OptimisticLockerInnerInterceptor());

        // 5. 防全表更新/删除
        interceptor.addInnerInterceptor(new PrimaryKeyInBlockAttackInnerInterceptor());

        // 6. 追踪表写操作前写入事务级日志上下文，须在分页之前
        interceptor.addInnerInterceptor(new ChangeTrackingContextInterceptor(changeTrackingTableCatalog));

        // 7. 分页拦截器必须位于最后
        interceptor.addInnerInterceptor(pagination);
        return interceptor;
    }

    /**
     * 将一级缓存限制在单条语句内，避免批量写入后再次查询仍返回旧数据
     * 批量写入使用独立执行器，无法清除调用方会话中缓存的查询结果
     *
     * @return {@link ConfigurationCustomizer} 一级缓存作用域配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    @Bean
    public ConfigurationCustomizer localCacheScopeCustomizer() {
        return configuration -> configuration.setLocalCacheScope(LocalCacheScope.STATEMENT);
    }

    /**
     * 注册 UUID TypeHandler，日志表 UUIDv7 主键的 autoResultMap 和参数绑定都依赖它
     *
     * @return {@link ConfigurationCustomizer} UUID 类型注册
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    @Bean
    public ConfigurationCustomizer uuidTypeHandlerCustomizer() {
        return configuration -> {
            UuidTypeHandler handler = new UuidTypeHandler();
            configuration.getTypeHandlerRegistry().register(UUID.class, JdbcType.OTHER, handler);
            configuration.getTypeHandlerRegistry().register(UUID.class, handler);
        };
    }

    /**
     * 注册雪花主键生成器，未配置时按主机名和 PID 推导节点标识
     * 可通过 {@code panova.mybatis.id.worker-id} 和 {@code panova.mybatis.id.datacenter-id} 指定节点标识
     *
     * @param workerId     工作节点 ID（0~31），未配置时为 null
     * @param datacenterId 数据中心 ID（0~31），未配置时为 null
     * @return {@link IdentifierGenerator} 主键生成器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    @Bean
    public IdentifierGenerator identifierGenerator(@Value("${panova.mybatis.id.worker-id:#{null}}") Long workerId,
                                                   @Value("${panova.mybatis.id.datacenter-id:#{null}}") Long datacenterId) {
        return new SnowflakeIdGenerator(workerId, datacenterId);
    }
}
