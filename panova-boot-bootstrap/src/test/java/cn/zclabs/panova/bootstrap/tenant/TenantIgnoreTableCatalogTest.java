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

package cn.zclabs.panova.bootstrap.tenant;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTableProvider;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTableRegistry;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.core.type.filter.TypeFilter;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * 汇总全部模块和插件声明的租户忽略表，防止新增、删除注解或声明方时意外改变租户隔离范围
 * <p>
 * 有意调整清单时，同步修改 {@link #EXPECTED}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
class TenantIgnoreTableCatalogTest {

    /** 扫描的业务代码包 */
    private static final String[] BASE_PACKAGES = {"cn.zclabs.panova.modules", "cn.zclabs.panova.plugins"};

    /** 当前不追加统一租户条件的全部物理表 */
    private static final Set<String> EXPECTED = Set.of(
        // 用户、身份和个人表格、工作台配置按用户保存，由仓储显式限定范围
        "sys_user", "sys_identity", "sys_user_table_layout", "sys_user_table_view", "sys_user_dashboard_layout",
        // 平台维护或平台与租户共用的主数据
        "sys_menu", "sys_dict", "sys_dict_item", "sys_setting_definition", "sys_setting_value",
        "sys_table_filter_field", "sys_file_storage",
        // 单据模板同表保存平台与租户行，租户要读平台模板，由仓储按工作区显式限定
        "sys_file_template",
        // 租户、套餐、成员关系、邀请与开通菜单
        // 租户管理员按租户查邀请，被邀请人从个人中心按自己的用户 ID 查邀请
        "sys_tenant", "sys_tenant_user", "sys_tenant_invitation", "sys_tenant_menu", "sys_tenant_plan",
        // 月度用量由后台累计，仓储始终显式限定租户
        "sys_tenant_usage",
        // 会话与代入审计同时涉及平台和租户，由仓储按归属显式限定
        "sys_login_session", "sys_impersonation_session",
        // 编码规则、计数和已发编号同时存在平台与租户数据，由仓储按工作区显式限定
        "sys_code_rule", "sys_code_sequence", "sys_code_issued",
        // 消息场景配置和模板同表保存平台与租户行，渠道账号只属于平台但租户需要读取，由仓储显式限定；
        // 消息和投递由后台在平台身份下领取，平台公告及其个人行跨工作区共享，同样由仓储显式限定
        "sys_message_scene", "sys_message_channel", "sys_message_template", "sys_message", "sys_message_delivery",
        "sys_announcement",
        // 回收站同表保存平台与租户记录，后台到期清理任务跨工作区扫描，由仓储显式限定范围
        "sys_recycle_bin",
        // 日志表的租户可见范围由 LogQueryGuard 显式拼条件
        "log_operation", "log_data_change", "log_api", "log_exception", "log_login");

    @Test
    void declaredTablesMatchTheExpectedCatalog() {
        // 收集 DO 类型和表名，模拟应用启动后 Mapper 已登记的表元数据
        List<TableInfo> tables = mainClasses(new AnnotationTypeFilter(TableName.class))
            .map(TenantIgnoreTableCatalogTest::tableInfo).toList();

        List<TenantIgnoreTableProvider> providers = mainClasses(new AssignableTypeFilter(TenantIgnoreTableProvider.class))
            .map(TenantIgnoreTableCatalogTest::instantiate).toList();
        try (MockedStatic<TableInfoHelper> helper = mockStatic(TableInfoHelper.class, CALLS_REAL_METHODS)) {
            helper.when(TableInfoHelper::getTableInfos).thenReturn(tables);
            var registry = new TenantIgnoreTableRegistry(providers);
            registry.afterSingletonsInstantiated();

            assertThat(registry.tableNames()).containsExactlyInAnyOrderElementsOf(EXPECTED);
        }
    }

    private static Stream<Class<?>> mainClasses(TypeFilter filter) {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(filter);
        return Stream.of(BASE_PACKAGES)
            .flatMap(base -> scanner.findCandidateComponents(base).stream())
            .map(BeanDefinition::getBeanClassName)
            .<Class<?>>map(TenantIgnoreTableCatalogTest::loadClass)
            .filter(type -> !type.getProtectionDomain().getCodeSource().getLocation().getPath().contains("/test/"))
            .distinct();
    }

    private static Class<?> loadClass(String name) {
        try {
            return Class.forName(name, false, TenantIgnoreTableCatalogTest.class.getClassLoader());
        } catch (ClassNotFoundException ex) {
            throw new IllegalStateException("无法加载类：%s".formatted(name), ex);
        }
    }

    private static TableInfo tableInfo(Class<?> type) {
        TableInfo tableInfo = mock(TableInfo.class);
        doReturn(type).when(tableInfo).getEntityType();
        when(tableInfo.getTableName()).thenReturn(type.getAnnotation(TableName.class).value());
        return tableInfo;
    }

    private static TenantIgnoreTableProvider instantiate(Class<?> type) {
        try {
            return (TenantIgnoreTableProvider) type.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("声明方需要无参构造器：%s".formatted(type.getName()), ex);
        }
    }
}
