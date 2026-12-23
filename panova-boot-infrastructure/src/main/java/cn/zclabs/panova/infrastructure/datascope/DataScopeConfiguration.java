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

package cn.zclabs.panova.infrastructure.datascope;

import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeAssignment;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeCompiler;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceProvider;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.infrastructure.datascope.write.persistence.DataScopeRowCountMapper;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTableRegistry;
import cn.zclabs.panova.infrastructure.tablefilter.compile.ResourceFilterCompiler;
import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * 装配资源注册表和数据范围编译器，并扫描写入复查使用的计数 Mapper
 * <p>
 * 运行时授权数据由业务模块提供；没有实现时，编译器使用空来源并返回无行条件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Configuration
@MapperScan(basePackageClasses = DataScopeRowCountMapper.class, annotationClass = Mapper.class)
public class DataScopeConfiguration {

    /**
     * 创建资源注册表，实际扫描与外部提供方登记在单例初始化完成后的回调中执行
     *
     * @param tenantIgnoreTableRegistry 不追加租户条件的表
     * @param dataResourceProviders     插件提供的额外数据资源
     * @return {@link DataResourceRegistry} 数据资源目录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Bean
    public DataResourceRegistry dataResourceRegistry(TenantIgnoreTableRegistry tenantIgnoreTableRegistry,
                                                     ObjectProvider<DataResourceProvider> dataResourceProviders) {
        return new DataResourceRegistry(tenantIgnoreTableRegistry, dataResourceProviders.orderedStream().toList());
    }

    /**
     * 延迟创建编译器并选择运行时来源，避免装配阶段提前初始化业务依赖
     * <p>
     * 没有运行时实现时使用空来源；多个实现且无法确定唯一候选时仍由 Spring 拒绝装配
     *
     * @param runtimeProviders       业务模块提供的运行时实现
     * @param resourceFilterCompiler 角色授权筛选编译器
     * @return {@link DataScopeCompiler} 条件编译器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Bean
    @Lazy
    public DataScopeCompiler dataScopeCompiler(ObjectProvider<DataScopeRuntimeProvider> runtimeProviders,
                                               ResourceFilterCompiler resourceFilterCompiler) {
        // 没有业务模块时使用空实现，参与数据权限的请求会得到无行可见条件
        DataScopeRuntimeProvider provider = runtimeProviders.getIfAvailable(EmptyRuntimeProvider::new);
        return new DataScopeCompiler(provider, resourceFilterCompiler);
    }

    /**
     * 缺少业务运行时实现时使用的空来源，不提供角色规则或任何授权 ID
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static final class EmptyRuntimeProvider implements DataScopeRuntimeProvider {

        /**
         * 返回空角色规则，使编译器按无数据权限处理
         *
         * @param resourceCode 待查询的资源编码，本实现不读取
         * @param action       读写操作，本实现不读取
         * @return {@link List} 空角色规则列表
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        @Override
        public List<DataScopeAssignment> listAssignments(String resourceCode, DataScopeAction action) {
            return List.of();
        }

        /**
         * 返回空组织范围，不展开传入的根节点
         *
         * @param rootIds     组织根节点 ID，本实现不读取
         * @param includeSelf 是否包含根节点，本实现不读取
         * @return {@link Set} 空组织 ID 集合
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        @Override
        public Set<Long> expandOrgIds(Collection<Long> rootIds, boolean includeSelf) {
            return Set.of();
        }

        /**
         * 返回空部门范围，不展开传入的根节点
         *
         * @param rootIds 部门根节点 ID，本实现不读取
         * @return {@link Set} 空部门 ID 集合
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        @Override
        public Set<Long> expandDeptIds(Collection<Long> rootIds) {
            return Set.of();
        }

        /**
         * 返回空用户范围，不保留任何候选成员
         *
         * @param userIds 候选用户 ID，本实现不读取
         * @return {@link Set} 空用户 ID 集合
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        @Override
        public Set<Long> retainActiveTenantUsers(Collection<Long> userIds) {
            return Set.of();
        }
    }
}
