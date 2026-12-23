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

package cn.zclabs.panova.modules.system.domain.valueobject;

import cn.zclabs.panova.common.context.UserContext;

import java.util.Objects;

/**
 * 角色归属只读模型：属于平台还是某个租户
 *
 * @param roleId   角色 ID
 * @param tenantId 归属租户 ID；平台角色为 {@code null}
 * @param code     角色编码，可为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
public record SysRoleOwnership(Long roleId, Long tenantId, String code) {

    /**
     * 判断角色是否属于平台工作区；平台角色不绑定租户
     *
     * @return {@code boolean} true 表示平台角色
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean isPlatform() {
        return tenantId == null;
    }

    /**
     * 判断角色是否属于当前工作区：平台工作区只接受平台角色，租户工作区只接受同一租户角色
     *
     * @param context 当前会话
     * @return {@code boolean} true 表示角色属于当前工作区
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean belongsTo(UserContext.Session context) {
        return context.isPlatform() ? isPlatform() : Objects.equals(context.tenantId(), tenantId);
    }
}
