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

package cn.zclabs.panova.modules.sales;

import cn.zclabs.panova.modules.system.api.approval.SysApprovalApi;

import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionWriteGuard;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.log.OperationLogTestSupport;
import cn.zclabs.panova.modules.sales.application.assembler.SalesOrderAssembler;
import cn.zclabs.panova.modules.sales.application.service.SalesOrderService;
import cn.zclabs.panova.modules.sales.domain.repository.SalesOrderRepository;
import cn.zclabs.panova.modules.system.api.coderule.SysCodeRuleApi;
import cn.zclabs.panova.modules.system.api.customfield.SysCustomFieldApi;
import cn.zclabs.panova.modules.system.api.file.SysFileApi;
import cn.zclabs.panova.modules.system.api.org.SysOrgAffiliationApi;
import cn.zclabs.panova.modules.system.api.recyclebin.SysRecycleBinApi;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

import java.util.List;
import java.util.Objects;

import static org.mockito.Mockito.mock;

/**
 * 销售订单测试夹具，统一装配 {@link SalesOrderService} 的默认测试替身
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public final class SalesOrderTestSupport {

    private SalesOrderTestSupport() {
    }

    /**
     * 创建 {@link SalesOrderService} 测试构建器，未显式指定的依赖默认使用空替身
     *
     * @param repository 销售订单仓储替身
     * @return {@link ServiceBuilder} 服务构建器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static ServiceBuilder serviceBuilder(SalesOrderRepository repository) {
        return new ServiceBuilder(repository);
    }

    /**
     * {@link SalesOrderService} 单元测试构建器，保留显式绑定的替身并为其余依赖提供安全默认值
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static final class ServiceBuilder {

        /**
         * 销售订单仓储
         */
        private final SalesOrderRepository repository;

        /**
         * 销售订单对象转换器
         */
        private SalesOrderAssembler assembler = mock(SalesOrderAssembler.class);

        /**
         * 编码规则接口
         */
        private SysCodeRuleApi codeRuleApi = mock(SysCodeRuleApi.class);

        /**
         * 自定义字段校验接口
         */
        private SysCustomFieldApi customFieldApi = mock(SysCustomFieldApi.class);

        /**
         * 字段权限授权器
         */
        private FieldPermissionAuthorizer authorizer = FieldPermissionAuthorizer.ALLOW_ALL;

        /**
         * 字段权限资源类型列表
         */
        private List<Class<?>> fieldPermissionTypes = List.of();

        /**
         * 操作日志记录器，为空时按默认本地消息源构造
         */
        private OperationLogRecorder operationLog;

        private ServiceBuilder(SalesOrderRepository repository) {
            this.repository = Objects.requireNonNull(repository, "repository");
        }

        /**
         * 指定订单对象转换器
         *
         * @param value 订单对象转换器实例或替身
         * @return {@link ServiceBuilder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        public ServiceBuilder assembler(SalesOrderAssembler value) {
            this.assembler = Objects.requireNonNull(value, "assembler");
            return this;
        }

        /**
         * 指定编码规则接口
         *
         * @param value 编码规则接口替身
         * @return {@link ServiceBuilder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        public ServiceBuilder codeRuleApi(SysCodeRuleApi value) {
            this.codeRuleApi = Objects.requireNonNull(value, "codeRuleApi");
            return this;
        }

        /**
         * 指定自定义字段校验接口
         *
         * @param value 自定义字段校验接口替身
         * @return {@link ServiceBuilder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        public ServiceBuilder customFieldApi(SysCustomFieldApi value) {
            this.customFieldApi = Objects.requireNonNull(value, "customFieldApi");
            return this;
        }

        /**
         * 指定字段权限授权器
         *
         * @param value 字段权限授权器
         * @return {@link ServiceBuilder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        public ServiceBuilder authorizer(FieldPermissionAuthorizer value) {
            this.authorizer = Objects.requireNonNull(value, "authorizer");
            return this;
        }

        /**
         * 指定需注册到写保护目录的字段权限资源类
         *
         * @param resourceTypes 字段权限资源类
         * @return {@link ServiceBuilder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        public ServiceBuilder fieldPermissionTypes(Class<?>... resourceTypes) {
            this.fieldPermissionTypes = resourceTypes == null ? List.of() : List.of(resourceTypes);
            return this;
        }

        /**
         * 指定操作日志记录器
         *
         * @param value 操作日志记录器
         * @return {@link ServiceBuilder} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        public ServiceBuilder operationLog(OperationLogRecorder value) {
            this.operationLog = Objects.requireNonNull(value, "operationLog");
            return this;
        }

        /**
         * 构造 {@link SalesOrderService} 测试实例
         *
         * @return {@link SalesOrderService} 已装配的服务实例
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        public SalesOrderService build() {
            OperationLogRecorder effectiveLog = Objects.requireNonNullElseGet(
                operationLog, () -> OperationLogTestSupport.recorder(mock(LogDispatcher.class)));
            return new SalesOrderService(
                repository,
                assembler,
                new StaticListableBeanFactory().getBeanProvider(SysApprovalApi.class),
                codeRuleApi,
                customFieldApi,
                mock(SysFileApi.class),
                mock(SysOrgAffiliationApi.class),
                mock(SysRecycleBinApi.class),
                new FieldPermissionWriteGuard(authorizer, new FieldPermissionRegistry(fieldPermissionTypes)),
                authorizer,
                effectiveLog);
        }
    }
}
