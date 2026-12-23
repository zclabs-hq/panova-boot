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

import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import cn.zclabs.panova.modules.system.infrastructure.persistence.repository.SysImpersonationSessionRepositoryImpl;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.time.Instant;

/**
 * 平台代入审计数据对象，映射 sys_impersonation_session 表；该表无 {@code tenant_id} 列
 * 一条代入记录同时涉及平台管理员与目标租户，无法归属单一租户，因此由
 * {@code @TenantIgnoreTable} 关闭该表的自动租户条件
 * 查询范围由
 * {@link SysImpersonationSessionRepositoryImpl}
 * 按发起人、目标用户和目标租户等字段明确限制
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Getter
@Setter
@TenantIgnoreTable
@TableName(value = "sys_impersonation_session", excludeProperty = {"tenantId"})
public class SysImpersonationSessionDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = 2937851046293841057L;

    /**
     * 代入访问令牌的 SHA-256 十六进制哈希值
     */
    private String tokenValueHash;

    /**
     * 发起代入的平台管理员用户ID
     */
    private Long actorUserId;

    /**
     * 发起者账号
     */
    private String actorAccount;

    /**
     * 发起者真实姓名
     */
    private String actorRealName;

    /**
     * 被代入的目标用户ID
     */
    private Long targetUserId;

    /**
     * 目标账号
     */
    private String targetAccount;

    /**
     * 目标真实姓名
     */
    private String targetRealName;

    /**
     * 目标租户ID
     */
    private Long targetTenantId;

    /**
     * 目标租户名称
     */
    private String targetTenantName;

    /**
     * 目标用户在目标租户的成员关系ID
     */
    private Long targetTenantUserId;

    /**
     * 代入理由（必填）
     */
    private String reason;

    /**
     * 发起代入时的客户端 IP
     */
    private String clientIp;

    /**
     * 发起代入时的 IP 归属地
     */
    private String clientRegion;

    /**
     * 发起代入时的浏览器 User-Agent
     */
    private String userAgent;

    /**
     * 代入状态：1-ACTIVE 0-ENDED 2-EXPIRED 3-FORCE_REVOKED
     */
    private Integer status;

    /**
     * 代入开始时间
     */
    private Instant startedAt;

    /**
     * 代入期间最近一次记录请求信息的时间
     */
    private Instant lastAuditedAt;

    /**
     * 代入退出时间
     */
    private Instant endedAt;

    /**
     * 退出原因
     */
    private String endReason;
}
