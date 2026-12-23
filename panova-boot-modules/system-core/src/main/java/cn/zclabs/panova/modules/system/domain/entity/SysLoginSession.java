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

package cn.zclabs.panova.modules.system.domain.entity;

import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.modules.system.api.enums.LoginSessionStatus;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.time.Instant;

/**
 * 登录会话领域实体
 * <p>
 * 每次登录落一条会话记录；更换刷新令牌时把旧哈希写入 {@code previousRefreshHash}，用于识别旧令牌是否被再次使用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Getter
@Setter
@SuperBuilder
public class SysLoginSession extends BaseEntity {

    @Serial
    private static final long serialVersionUID = -8923872708397203229L;

    /**
     * 会话所属用户ID
     */
    private Long userId;

    /**
     * 会话所属租户ID；平台会话为 null
     */
    private Long tenantId;

    /**
     * 会话所属租户成员关系ID；平台会话为 null
     */
    private Long tenantUserId;

    /**
     * 会话上下文类型，取 {@link WorkspaceType} 的 code：平台 1 或租户 2，登录后不可变
     */
    private Integer contextType;

    /**
     * 登录端类型：WEB / MOBILE_APP / PDA_APP
     */
    private String loginDevice;

    /**
     * Sa-Token 访问令牌的 SHA-256 十六进制哈希值，不保存令牌明文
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
     * 是否记住登录：0-否 1-是；只有浏览器端勾选且平台允许时为 1，决定刷新令牌按哪个时长续期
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
     * 会话预计过期时间，根据刷新令牌的有效期计算
     */
    private Instant expiredAt;

    /**
     * 吊销时间，非 ACTIVE 时填写
     */
    private Instant revokedAt;

    /**
     * 吊销原因，例如 LOGOUT、KICKED、REUSE_DETECTED、REPLACED、TENANT_DISABLED、
     * TENANT_MEMBER_REMOVED 和 TENANT_MEMBER_DISABLED
     */
    private String revokeReason;

    /**
     * 判断是否为平台会话；平台会话不绑定租户
     *
     * @return {@code boolean} true 表示平台会话
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public boolean isPlatform() {
        return tenantId == null;
    }

    /**
     * 判断会话是否记住登录；签发和轮换刷新令牌时据此选择有效期
     *
     * @return {@code boolean} true 表示记住登录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public boolean isRemembered() {
        return FlagUtils.isTrue(this.rememberMe);
    }

    /**
     * 判断登录会话是否仍处于活跃状态
     *
     * @return {@code boolean} true 表示活跃
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public boolean isActive() {
        return LoginSessionStatus.ACTIVE.matches(this.status);
    }
}
