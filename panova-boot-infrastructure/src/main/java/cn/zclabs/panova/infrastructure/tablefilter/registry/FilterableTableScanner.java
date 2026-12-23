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

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.zclabs.panova.common.core.FilterPageQuery;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.infrastructure.tablefilter.FilterableTable;
import io.swagger.v3.oas.annotations.Operation;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.BeanInitializationException;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * 从 Controller 方法上的 {@link FilterableTable} 收集表格入口
 * <p>
 * 映射注册表只提供已注册方法，注解写在方法上，这里不推断 Mapper 或 SQL
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
public final class FilterableTableScanner {

    private FilterableTableScanner() {
    }

    /**
     * 收集方法上的表格注解，包括同一接口的多个工作区
     * <p>
     * 没有该注解的接口会被跳过
     *
     * @param mappings MVC 映射
     * @return {@link List} 表格定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public static List<FilterableTableDefinition> scan(List<RequestMappingHandlerMapping> mappings) {
        return mappings.stream().map(RequestMappingHandlerMapping::getHandlerMethods)
            .map(java.util.Map::values).flatMap(Collection::stream)
            .flatMap(handler -> Arrays.stream(handler.getMethod().getAnnotationsByType(FilterableTable.class))
                .map(annotation -> read(handler, annotation)))
            .toList();
    }

    /**
     * 校验工作区、权限声明（含多权限码和匹配模式）与唯一分页请求体，再生成表格定义
     *
     * @param handler    处理器方法
     * @param annotation 表格注解
     * @return {@link FilterableTableDefinition} 表格定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    private static FilterableTableDefinition read(HandlerMethod handler, FilterableTable annotation) {
        String tableKey = annotation.tableKey();
        if (StringUtils.isBlank(tableKey)) {
            throw new BeanInitializationException("筛选注解缺少 tableKey：%s".formatted(handler));
        }
        WorkspaceType workspace = annotation.workspace();
        if (workspace != WorkspaceType.PLATFORM && workspace != WorkspaceType.TENANT) {
            throw new BeanInitializationException("表格页面只能属于平台或租户工作区：%s".formatted(tableKey));
        }
        // 页面身份必须绑定明确权限，不能因登记了筛选能力而默认放行
        SaCheckPermission permission = AnnotationUtils.findAnnotation(handler.getMethod(), SaCheckPermission.class);
        if (lacksPagePermission(permission)) {
            throw new BeanInitializationException("筛选分页接口缺少权限声明：%s".formatted(tableKey));
        }
        Operation operation = AnnotationUtils.findAnnotation(handler.getMethod(), Operation.class);
        String label = Optional.ofNullable(operation).map(Operation::summary)
            .filter(StringUtils::isNotBlank).orElse(tableKey);
        Class<?> queryType = requireQueryDto(handler.getMethod(), tableKey);
        return FilterableTableDefinition.builder()
            .tableKey(tableKey)
            .label(label)
            .workspaceType(workspace)
            .permissions(List.of(permission.value()))
            .permissionMode(permission.mode())
            .queryDtoType(queryType)
            .controllerType(handler.getBeanType())
            .sorting(annotation.sorting())
            .fields(FilterFieldCatalog.catalog(queryType, annotation.sorting()))
            .build();
    }

    /**
     * 分页入口是否缺少可用权限码
     * <p>
     * 未声明、空数组或存在空白权限码均视为声明缺失
     *
     * @param permission 方法上的权限注解，未声明时为空
     * @return {@code boolean} 没有可用权限码时为真
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    private static boolean lacksPagePermission(SaCheckPermission permission) {
        String[] codes = permission == null ? null : permission.value();
        return ObjectUtils.isEmpty(codes) || Arrays.stream(codes).anyMatch(StringUtils::isBlank);
    }

    /**
     * 查找唯一的分页请求体
     *
     * @param method   Controller 方法
     * @param tableKey 表格标识
     * @return {@link Class} QueryDTO 类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    private static Class<?> requireQueryDto(Method method, String tableKey) {
        List<Parameter> bodies = Arrays.stream(method.getParameters())
            .filter(parameter -> AnnotationUtils.findAnnotation(parameter, RequestBody.class) != null)
            .toList();
        if (bodies.size() != 1 || !FilterPageQuery.class.isAssignableFrom(bodies.getFirst().getType())) {
            throw new BeanInitializationException("筛选分页请求体必须继承 FilterPageQuery：%s".formatted(tableKey));
        }
        return bodies.getFirst().getType();
    }
}
