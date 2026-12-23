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

package cn.zclabs.panova.infrastructure.persistence.mybatis;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.entity.*;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantWriteGuard;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Objects;

/**
 * 按对象支持的接口填充审计字段、初始乐观锁版本、租户和新增时的组织部门归属
 * <p>
 * 插入时按 MyBatis 字段元数据补充空值，更新时覆盖修改人和修改时间
 * 审计人取用户上下文，租户、组织和部门取用户上下文中的当前会话；临时进入平台或工作区时会话不带组织和部门，不补充归属
 * 不要求对象继承 BaseDO，租户归属校验在插入及支持更新审计的对象上执行
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-18
 */
@Component
public class AuditFieldFillHandler implements MetaObjectHandler {

    /**
     * 按对象支持的接口填充审计字段、初始乐观锁版本和归属，并校验租户
     * 同次填充共用当前时刻，平台上下文不清除对象上已有的租户值
     *
     * @param metaObject 当前待插入对象的 MyBatis 元信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public void insertFill(MetaObject metaObject) {
        // 1. 按对象支持的接口补充创建和更新审计，同次填充使用相同时间
        Object originalObject = metaObject.getOriginalObject();
        Instant now = Instant.now();
        UserContext user = UserContextHolder.get();
        // 只读实际绑定的会话；未建立会话时按平台处理，不补充租户、组织和部门
        UserContext.Session session = Objects.requireNonNullElseGet(
            UserContextHolder.peekSession(), UserContext.Session::platform);

        if (originalObject instanceof HasCreated) {
            this.strictInsertFill(metaObject, "createdAt", Instant.class, now);
            this.strictInsertFill(metaObject, "createdBy", Long.class, user.userId());
            this.strictInsertFill(metaObject, "createdByName", String.class, user.realName());
        }
        if (originalObject instanceof HasUpdated) {
            this.strictInsertFill(metaObject, "updatedAt", Instant.class, now);
            this.strictInsertFill(metaObject, "updatedBy", Long.class, user.userId());
            this.strictInsertFill(metaObject, "updatedByName", String.class, user.realName());
        }
        if (originalObject instanceof HasVersion) {
            this.strictInsertFill(metaObject, "version", Integer.class, 0);
        }

        // 2. 校验租户归属，未指定归属时补充当前租户 ID
        if (originalObject instanceof HasTenant) {
            TenantWriteGuard.assertCanWrite(originalObject);

            Long tenantId = session.isTenant() ? session.tenantId() : null;
            if (tenantId != null) {
                this.strictInsertFill(metaObject, "tenantId", Long.class, tenantId);
            }
        }

        // 3. 用会话中的当前组织和部门补充空字段，会话没有归属时保持为空
        if (originalObject instanceof HasOrg) {
            this.strictInsertFill(metaObject, "orgId", Long.class, session.currentOrgId());
        }
        if (originalObject instanceof HasDept) {
            this.strictInsertFill(metaObject, "deptId", Long.class, session.currentDeptId());
        }
    }

    /**
     * 对实现 HasUpdated 的对象校验租户归属，并将修改人和修改时间更新为本次操作的值
     * 不实现 HasUpdated 的对象直接跳过，不在本方法更改租户字段
     *
     * @param metaObject MyBatis 元对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public void updateFill(MetaObject metaObject) {
        Object originalObject = metaObject.getOriginalObject();
        if (!(originalObject instanceof HasUpdated)) {
            return;
        }

        // 1. 租户身份下不允许更新其他租户的数据
        TenantWriteGuard.assertCanWrite(originalObject);

        // 2. 覆盖实体中上一次的修改人和时间，记录本次操作
        UserContext user = UserContextHolder.get();
        this.setFieldValByName("updatedAt", Instant.now(), metaObject);
        this.setFieldValByName("updatedBy", user.userId(), metaObject);
        this.setFieldValByName("updatedByName", user.realName(), metaObject);
    }
}
