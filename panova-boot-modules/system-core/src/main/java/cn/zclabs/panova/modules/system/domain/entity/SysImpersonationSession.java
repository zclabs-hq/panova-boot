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
import cn.zclabs.panova.modules.system.api.enums.ImpersonationStatus;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.time.Instant;

/**
 * 平台代入审计领域实体
 * <p>
 * 每次代入落一条审计记录，用代入令牌的 SHA-256 哈希值检索；结束或过期后不能再回到 {@code ACTIVE}，避免历史记录被改写
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Getter
@Setter
@SuperBuilder
public class SysImpersonationSession extends BaseEntity {

    @Serial
    private static final long serialVersionUID = -635288400623978948L;

    /**
     * 代入访问令牌的 SHA-256 十六进制哈希值，不保存令牌明文
     */
    private String tokenValueHash;

    /**
     * 发起代入的平台管理员用户ID
     */
    private Long actorUserId;

    /**
     * 发起者账号（冗余，便于审计列表直接展示，无需关联 sys_user）
     */
    private String actorAccount;

    /**
     * 发起者真实姓名（冗余）
     */
    private String actorRealName;

    /**
     * 被代入的目标用户ID
     */
    private Long targetUserId;

    /**
     * 目标账号（冗余）
     */
    private String targetAccount;

    /**
     * 目标真实姓名（冗余）
     */
    private String targetRealName;

    /**
     * 目标租户 ID，代入操作必须指定具体租户
     */
    private Long targetTenantId;

    /**
     * 目标租户名称（冗余）
     */
    private String targetTenantName;

    /**
     * 目标用户在目标租户的成员关系ID
     */
    private Long targetTenantUserId;

    /**
     * 代入理由（必填，1~256 字符）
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
     * 退出原因：LOGOUT / EXPIRED / FORCE_REVOKED 等
     */
    private String endReason;

    /**
     * 判断代入会话是否仍在进行中
     *
     * @return {@code boolean} true 表示进行中
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public boolean isActive() {
        return ImpersonationStatus.ACTIVE.matches(this.status);
    }
}
