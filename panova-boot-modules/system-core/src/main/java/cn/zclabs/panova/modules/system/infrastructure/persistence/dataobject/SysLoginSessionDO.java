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

import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.time.Instant;

/**
 * 登录会话表映射，租户切换会更新归属，查询须显式限定会话范围
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Getter
@Setter
@TenantIgnoreTable
@TableName(value = "sys_login_session")
public class SysLoginSessionDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = 7421398205146832015L;

    /**
     * 会话所属用户ID
     */
    private Long userId;

    /**
     * 会话所属租户成员关系ID；平台会话为 null
     */
    private Long tenantUserId;

    /**
     * 会话上下文类型，取 {@link WorkspaceType} 的 code：平台 1 或租户 2
     */
    private Integer contextType;

    /**
     * 登录端类型：WEB / MOBILE_APP / PDA_APP
     */
    private String loginDevice;

    /**
     * Sa-Token 访问令牌的 SHA-256 hex 哈希
     */
    private String accessTokenHash;

    /**
     * 当前刷新令牌 SHA-256 hex 哈希
     */
    private String refreshTokenHash;

    /**
     * 上一个刷新令牌的 SHA-256 十六进制哈希值，用于判断旧令牌是否被重复使用
     */
    private String previousRefreshHash;

    /**
     * 是否记住登录：0-否 1-是
     */
    private Integer rememberMe;

    /**
     * 登录时客户端 IP
     */
    private String clientIp;

    /**
     * 登录时 IP 归属地
     */
    private String clientRegion;

    /**
     * 登录时浏览器 User-Agent 原文
     */
    private String userAgent;

    /**
     * 会话状态：1-ACTIVE 0-REVOKED 2-EXPIRED
     */
    private Integer status;

    /**
     * 最近一次活跃时间
     */
    private Instant lastActiveAt;

    /**
     * 会话预计过期时间
     */
    private Instant expiredAt;

    /**
     * 吊销时间
     */
    private Instant revokedAt;

    /**
     * 吊销原因
     */
    private String revokeReason;
}
