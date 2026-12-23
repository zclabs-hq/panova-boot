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

package cn.zclabs.panova.infrastructure.log.capture;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.infrastructure.scaffold.AbstractController;
import cn.zclabs.panova.infrastructure.scaffold.CrudPermissionAction;
import io.swagger.v3.oas.annotations.Operation;
import org.apache.commons.lang3.StringUtils;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.RequestMapping;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

/**
 * 从接口注解或通用 CRUD 约定读取日志名称、权限码和接口日志的记录方式，不执行权限检查
 * 权限码列表只记录声明内容，不在本记录中解释注解的组合模式或数据范围
 *
 * @param actionName      接口名称
 * @param permissionCodes 接口权限码列表
 * @param logMode         接口日志的记录方式，未声明 {@link ApiLog} 时完整记录
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
public record ApiOperationMetadata(String actionName, List<String> permissionCodes, ApiLogMode logMode) {

    /**
     * 请求没有匹配到控制器方法时使用的元数据，完整记录
     */
    public static final ApiOperationMetadata EMPTY = new ApiOperationMetadata(null, List.of(), ApiLogMode.FULL);

    /**
     * 解析接口及继承 CRUD 的声明
     *
     * @param method 实际接口方法
     * @param type   控制器类型
     * @return {@link ApiOperationMetadata} 接口元数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public static ApiOperationMetadata read(Method method, Class<?> type) {
        Operation operation = AnnotatedElementUtils.findMergedAnnotation(method, Operation.class);
        String name = operation == null ? null : StringUtils.trimToNull(operation.summary());
        ApiLogMode logMode = logModeOf(method, type);
        // 方法权限优先于控制器权限；只在两者缺失时推导标准 CRUD 动作
        SaCheckPermission permission = AnnotatedElementUtils.findMergedAnnotation(method, SaCheckPermission.class);
        if (permission == null) {
            permission = AnnotatedElementUtils.findMergedAnnotation(type, SaCheckPermission.class);
        }
        if (permission != null) {
            return new ApiOperationMetadata(name, Arrays.stream(permission.value())
                .filter(StringUtils::isNotBlank).distinct().toList(), logMode);
        }
        RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(type, RequestMapping.class);
        if (AbstractController.class.isAssignableFrom(type) && mapping != null) {
            String[] paths = mapping.value().length > 0 ? mapping.value() : mapping.path();
            String prefix = paths.length == 0 ? Chars.EMPTY
                : paths[0].replaceAll("^/|/$", Chars.EMPTY).replace(Chars.SLASH, Chars.COLON);
            return new ApiOperationMetadata(name, CrudPermissionAction.fromControllerMethod(method.getName())
                .map(action -> List.of("%s:%s".formatted(prefix, action.getPermissionSuffix())))
                .orElseGet(List::of), logMode);
        }
        return new ApiOperationMetadata(name, List.of(), logMode);
    }

    /**
     * 读取接口日志的记录方式，方法上的声明优先于控制器上的；继承的通用 CRUD 方法按控制器上的声明
     *
     * @param method 实际接口方法
     * @param type   控制器类型
     * @return {@link ApiLogMode} 记录方式，都没有声明时为 {@link ApiLogMode#FULL}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static ApiLogMode logModeOf(Method method, Class<?> type) {
        ApiLog declared = AnnotatedElementUtils.findMergedAnnotation(method, ApiLog.class);
        if (declared == null) {
            declared = AnnotatedElementUtils.findMergedAnnotation(type, ApiLog.class);
        }
        return declared == null ? ApiLogMode.FULL : declared.value();
    }
}
