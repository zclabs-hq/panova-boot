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

package cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject;

import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeMasked;
import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTracked;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import cn.zclabs.panova.infrastructure.persistence.mybatis.JsonbStringTypeHandler;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.type.JdbcType;

import java.io.Serial;
import java.time.Instant;

/**
 * 登录身份数据对象，映射 {@code sys_identity} 表；该表没有 {@code tenant_id} 列，
 * 因此通过 {@code excludeProperty} 排除 {@link BaseDO} 的租户字段映射，并由
 * {@code @TenantIgnoreTable} 跳过租户行级隔离
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Getter
@Setter
@TenantIgnoreTable
@ChangeTracked
@TableName(value = "sys_identity", excludeProperty = {"tenantId"})
public class SysIdentityDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = -8021547693215740028L;

    /**
     * 用户ID，关联 sys_user.id
     */
    private Long userId;

    /**
     * 登录身份类型，如 ACCOUNT、PHONE、EMAIL
     */
    private String identityType;

    /**
     * 登录标识，如账号、手机号、邮箱
     */
    private String identifier;

    /**
     * 第三方账号昵称；邮箱、手机号为空
     */
    private String displayName;

    /**
     * 第三方平台附加标识，JSON 对象
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String extra;

    /**
     * 凭据密文：账号密码登录存 BCrypt 哈希，免密类可为空
     */
    @ChangeMasked
    private String credential;

    /**
     * 是否已验证：0-未验证 1-已验证
     */
    private Integer verifiedFlag;

    /**
     * 完成验证或绑定的时间
     */
    private Instant verifiedAt;

    /**
     * 身份状态：0-禁用 1-启用
     */
    private Integer status;
}
