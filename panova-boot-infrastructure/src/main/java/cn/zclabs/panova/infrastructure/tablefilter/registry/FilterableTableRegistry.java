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

package cn.zclabs.panova.infrastructure.tablefilter.registry;

import cn.dev33.satoken.annotation.SaMode;
import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.context.BackgroundIdentity;
import cn.zclabs.panova.common.core.FilterPageQuery;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlIdentifiers;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 按表格身份保存 Controller 和 QueryDTO 字段目录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Slf4j
public class FilterableTableRegistry implements SmartInitializingSingleton {

    /**
     * 已注册的 Controller 方法
     * <p>
     * {@code @FilterableTable} 写在方法上，启动后交给 {@link FilterableTableScanner} 读取
     */
    private final ObjectProvider<RequestMappingHandlerMapping> handlerMappings;

    /**
     * 按表格标识索引
     */
    private volatile Map<String, FilterableTableDefinition> byTableKey = Map.of();

    /**
     * 相同 DTO 在两个工作区可分别配置
     */
    private volatile Map<WorkspaceQueryKey, FilterableTableDefinition> byQueryType = Map.of();

    /**
     * 构造表格注册表
     *
     * @param handlerMappings MVC 映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public FilterableTableRegistry(ObjectProvider<RequestMappingHandlerMapping> handlerMappings) {
        this.handlerMappings = handlerMappings;
    }

    /**
     * 按 tableKey 查找已登记表格，未登记时返回空，不校验当前工作区或权限
     *
     * @param tableKey 表格标识
     * @return {@link Optional} 已登记表格定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public Optional<FilterableTableDefinition> findByTableKey(String tableKey) {
        if (StringUtils.isBlank(tableKey)) {
            return Optional.empty();
        }
        return Optional.ofNullable(byTableKey.get(tableKey));
    }

    /**
     * 按 tableKey 查找已登记表格，不校验当前工作区或权限
     *
     * @param tableKey 表格标识
     * @return {@link FilterableTableDefinition} 表格定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public FilterableTableDefinition require(String tableKey) {
        FilterableTableDefinition table = byTableKey.get(tableKey);
        if (table == null) {
            throw BizException.i18n("system.table-filter.registry.not-integrated");
        }
        return table;
    }

    /**
     * 查找并验证当前工作区与权限
     *
     * @param tableKey 表格标识
     * @return {@link FilterableTableDefinition} 当前请求可访问的表格
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public FilterableTableDefinition requireAccessible(String tableKey) {
        FilterableTableDefinition table = require(tableKey);
        WorkspaceContextGuard.assertMatches(table.workspaceType());
        checkTablePermissions(table);
        return table;
    }

    /**
     * 按表格声明的权限码和匹配模式校验当前请求或后台任务发起人的访问权限
     *
     * @param table 已登记的表格定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    private static void checkTablePermissions(FilterableTableDefinition table) {
        // 1. 校验表格声明的非空权限码
        List<String> required = table.permissions();
        if (ObjectUtils.isEmpty(required)) {
            throw new IllegalStateException("筛选表格缺少权限定义：%s".formatted(table.tableKey()));
        }
        String[] codes = required.toArray(String[]::new);

        // 2. 普通请求走当前登录会话鉴权，后台任务按发起人权限快照核对
        var initiatorPermissions = BackgroundIdentity.initiatorPermissions();
        if (initiatorPermissions == null) {
            if (table.permissionMode() == SaMode.OR) {
                StpUtil.checkPermissionOr(codes);
            } else {
                StpUtil.checkPermissionAnd(codes);
            }
            return;
        }
        boolean allowed = table.permissionMode() == SaMode.OR
            ? required.stream().anyMatch(code -> StpUtil.getStpLogic().hasElement(initiatorPermissions, code))
            : required.stream().allMatch(code -> StpUtil.getStpLogic().hasElement(initiatorPermissions, code));
        if (!allowed) {
            throw BizException.i18n("task.initiator.invalid");
        }
    }

    /**
     * 根据实际 QueryDTO 类型及当前工作区查找表格
     *
     * @param queryDtoType QueryDTO 类型
     * @return {@link FilterableTableDefinition} 当前请求可访问的表格
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public FilterableTableDefinition requireAccessibleByQueryType(Class<? extends FilterPageQuery> queryDtoType) {
        FilterableTableDefinition table = byQueryType.get(new WorkspaceQueryKey(queryDtoType, WorkspaceContextGuard.current()));
        if (table == null) {
            throw BizException.i18n("system.table-filter.registry.not-integrated");
        }
        return requireAccessible(table.tableKey());
    }

    /**
     * 返回全部已登记表格
     *
     * @return {@link List} 表格定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public List<FilterableTableDefinition> list() {
        return List.copyOf(byTableKey.values());
    }

    /**
     * 在单例初始化完成后扫描 MVC 表格入口，校验字段声明并建立只读索引
     * tableKey 或同工作区 QueryDTO 重复绑定时阻止启动，此阶段不检查 Mapper SQL
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    @Override
    public void afterSingletonsInstantiated() {
        // 映射只提供方法，@FilterableTable 在扫描器里从方法注解读取
        List<FilterableTableDefinition> tables = FilterableTableScanner.scan(handlerMappings.stream().toList())
            .stream().map(FilterableTableRegistry::validate).toList();
        byTableKey = index(tables, FilterableTableDefinition::tableKey, "表格页面 tableKey 重复注册：%s");
        byQueryType = index(tables,
            table -> new WorkspaceQueryKey(table.queryDtoType(), table.workspaceType()),
            "同工作区 QueryDTO 重复绑定：%s");
        log.info("表格筛选目录注册完成 tableCount={}", byTableKey.size());
    }

    /**
     * 验证字段定义，不要求此时存在具体 Mapper SQL
     *
     * @param table 扫描所得定义
     * @return {@link FilterableTableDefinition} 冻结后的定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    private static FilterableTableDefinition validate(FilterableTableDefinition table) {
        if (ObjectUtils.isEmpty(table.fields())) {
            throw new IllegalStateException("筛选表格未声明任何字段：%s".formatted(table.tableKey()));
        }
        Map<String, FilterFieldDefinition> fields = new LinkedHashMap<>();
        for (FilterFieldDefinition field : table.fields()) {
            if (incompleteDeclaration(field)) {
                throw new IllegalStateException("筛选字段声明不完整：%s.%s".formatted(table.tableKey(), field.fieldKey()));
            }
            // 声明齐全后才套布局和操作符规则，避免登记半有效目录
            if (TableFilterFieldValidator.isInvalidCatalog(field)) {
                throw new IllegalStateException("筛选字段配置不合法：%s.%s".formatted(table.tableKey(), field.fieldKey()));
            }
            if (fields.putIfAbsent(field.fieldKey(), field) != null) {
                throw new IllegalStateException("筛选表格字段重复：%s.%s".formatted(table.tableKey(), field.fieldKey()));
            }
        }
        return table.toBuilder().fields(List.copyOf(fields.values())).build();
    }

    /**
     * 字段标识、名称、来源、标量类型或提交位置是否缺失
     * <p>
     * 标识还要能作为 SQL 标识符，空白标识不会继续做正则匹配
     *
     * @param field 目录字段
     * @return {@code boolean} 声明不完整时为真
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    private static boolean incompleteDeclaration(FilterFieldDefinition field) {
        return StringUtils.isAnyBlank(field.fieldKey(), field.fieldName())
            || !SqlIdentifiers.PATTERN.matcher(field.fieldKey()).matches()
            || ObjectUtils.anyNull(field.source(), field.scalarType(), field.submitTarget());
    }

    /**
     * 构造唯一索引
     *
     * @param tables  表格定义
     * @param keyFn   唯一键提取器
     * @param message 重复时的提示
     * @param <K>     键类型
     * @return {@link Map} 不可修改的索引
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    private static <K> Map<K, FilterableTableDefinition> index(
        List<FilterableTableDefinition> tables, Function<FilterableTableDefinition, K> keyFn, String message) {
        return Map.copyOf(tables.stream().collect(Collectors.toMap(keyFn, Function.identity(),
            (first, ignored) -> {
                throw new IllegalStateException(message.formatted(keyFn.apply(first)));
            }, LinkedHashMap::new)));
    }

    /**
     * DTO 和工作区共同确定表格身份
     *
     * @param queryType DTO 类型
     * @param workspace 当前工作区
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    private record WorkspaceQueryKey(Class<?> queryType, WorkspaceType workspace) {
    }
}
