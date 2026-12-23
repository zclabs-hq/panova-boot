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

package cn.zclabs.panova.infrastructure.persistence.tenant;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.entity.HasTenant;
import cn.zclabs.panova.common.exception.BizException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;

/**
 * 在审计填充时检查带租户字段对象的归属，租户工作区不能指定其他租户 ID
 * <p>
 * 插入填充会调用本组件，更新填充仅在对象实现 HasUpdated 时调用
 * 检查的是传入对象的租户字段，不解析任意 UPDATE SET，旧行范围由租户拦截器处理
 * 平台入口的授权和目标租户合法性仍由应用服务确认
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TenantWriteGuard {

    /**
     * 仅校验实现 HasTenant 的非空对象，平台工作区的目标归属由调用服务确认
     * 租户工作区中未提供租户 ID 时留给填充器处理，已有 ID 与当前租户不同则拒绝
     *
     * @param entity 待写入的实体（可能为 null）
     * @throws BizException 对象已指定的租户 ID 与当前租户不同且处于租户工作区时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static void assertCanWrite(Object entity) {
        if (!(entity instanceof HasTenant hasTenant)) {
            return;
        }
        UserContext.Session context = UserContextHolder.session();
        if (context.isPlatform()) {
            // 平台身份可以指定租户 ID，权限由接口入口和 RBAC 检查
            return;
        }
        Long currentTenantId = context.tenantId();
        Long entityTenantId = hasTenant.getTenantId();
        if (ObjectUtils.isEmpty(entityTenantId)) {
            return;
        }
        if (entityTenantId.equals(currentTenantId)) {
            return;
        }
        log.warn("检测到跨租户写入，已拒绝: currentTenantId={}, entityTenantId={}, entity={}", currentTenantId, entityTenantId, entity.getClass().getSimpleName());
        throw BizException.i18n("system.tenant.write-denied");
    }
}
