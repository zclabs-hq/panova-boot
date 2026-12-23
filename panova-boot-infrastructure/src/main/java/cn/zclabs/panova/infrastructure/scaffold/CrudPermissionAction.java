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

package cn.zclabs.panova.infrastructure.scaffold;

import lombok.Getter;

import java.util.Arrays;
import java.util.Optional;

/**
 * 通用 CRUD 方法与权限码动作后缀的共享约定
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
public enum CrudPermissionAction {

    /**
     * 分页查询
     */
    PAGE("page", "page"),

    /**
     * 详情查询
     */
    DETAIL("detail", "getById"),

    /**
     * 创建
     */
    CREATE("create", "create"),

    /**
     * 更新
     */
    UPDATE("update", "update"),

    /**
     * 删除
     */
    DELETE("delete", "remove");

    /**
     * 权限码动作后缀
     */
    @Getter
    private final String permissionSuffix;

    /**
     * {@link AbstractController} 中对应的方法名
     */
    private final String controllerMethodName;

    /**
     * 关联 CRUD 权限动作与控制器方法名
     *
     * @param permissionSuffix     权限码中的动作后缀
     * @param controllerMethodName 对应的控制器方法名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    CrudPermissionAction(String permissionSuffix, String controllerMethodName) {
        this.permissionSuffix = permissionSuffix;
        this.controllerMethodName = controllerMethodName;
    }

    /**
     * 根据通用 Controller 方法名查找对应动作
     *
     * @param methodName Controller 方法名
     * @return {@link Optional} 匹配的动作；非通用 CRUD 方法返回空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static Optional<CrudPermissionAction> fromControllerMethod(String methodName) {
        return Arrays.stream(values())
            .filter(action -> action.controllerMethodName.equals(methodName))
            .findFirst();
    }
}
