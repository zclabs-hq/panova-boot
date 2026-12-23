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

package cn.zclabs.panova.common.enums;

import lombok.Getter;
import org.apache.commons.lang3.ObjectUtils;

import java.util.Arrays;
import java.util.Collection;

/**
 * 工作区与资源适用范围，{@link #ALL} 仅用于资源声明，不能作为运行身份
 * 接口和库里一律传 code：菜单域和登录会话只用平台 1、租户 2
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Getter
@ContractEnum(dict = true)
public enum WorkspaceType {

    /**
     * 仅平台后台可用
     */
    PLATFORM(1),

    /**
     * 仅租户工作区可用
     */
    TENANT(2),

    /**
     * 平台和租户工作区都可用
     */
    ALL(3);

    /**
     * 接口和库里统一使用的取值
     */
    private final int code;

    /**
     * 登记工作区类型的整数协议值
     *
     * @param code 工作区类型的整数协议值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    WorkspaceType(int code) {
        this.code = code;
    }

    /**
     * 根据整数协议值获取工作区类型
     *
     * @param code 工作区类型协议值
     * @return {@link WorkspaceType} 枚举实例；不存在返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static WorkspaceType of(Integer code) {
        if (code == null) {
            return null;
        }
        return Arrays.stream(values()).filter(scope -> scope.code == code).findFirst().orElse(null);
    }

    /**
     * 判断给定集合是否包含当前适用范围
     *
     * @param scopes 资源适用集合；空集合表示不归属任何工作区
     * @return {@code boolean} true 表示集合包含当前范围
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public boolean in(Collection<Integer> scopes) {
        return ObjectUtils.isNotEmpty(scopes) && scopes.contains(this.code);
    }

    /**
     * 判断当前适用范围是否覆盖指定工作区
     *
     * @param workspaceType 当前请求工作区
     * @return {@code boolean} true 表示该资源可在该工作区使用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public boolean covers(WorkspaceType workspaceType) {
        if (workspaceType == null || workspaceType == ALL) {
            return false;
        }
        return this == ALL || this == workspaceType;
    }
}
