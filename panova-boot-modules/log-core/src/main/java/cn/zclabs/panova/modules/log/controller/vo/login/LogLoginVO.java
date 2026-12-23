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

package cn.zclabs.panova.modules.log.controller.vo.login;

import cn.zclabs.panova.modules.log.controller.vo.LogRecordVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.time.Instant;

/**
 * 登录日志
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(title = "登录日志", description = "登录日志。")
public class LogLoginVO extends LogRecordVO {

    @Serial
    private static final long serialVersionUID = -8462000085611486748L;

    /**
     * 会话 ID
     */
    @Schema(title = "会话 ID", description = "关联 sys_login_session.id。")
    private Long sessionId;

    /**
     * 用户
     */
    @Schema(title = "用户", description = "事件主体用户。")
    private Long userId;

    /**
     * 账号
     */
    @Schema(title = "账号", description = "账号快照。")
    private String account;

    /**
     * 动作
     */
    @Schema(title = "动作", description = "LOGIN / LOGOUT 等。")
    private String action;

    /**
     * 结果
     */
    @Schema(title = "结果", description = "SUCCESS / REJECTED / FAILURE。")
    private String result;

    /**
     * 错误码
     */
    @Schema(title = "错误码", description = "错误码。")
    private String errorCode;

    /**
     * User-Agent
     */
    @Schema(title = "User-Agent", description = "浏览器或客户端标识。")
    private String userAgent;

    /**
     * 登录端
     */
    @Schema(title = "登录端", description = "WEB / MOBILE_APP / MINI_PROGRAM / PDA_APP。")
    private String loginDevice;

    /**
     * 代入会话
     */
    @Schema(title = "代入会话", description = "代入会话 ID。")
    private Long impersonationSessionId;

    /**
     * 代入时被代入成员的姓名，从 context 中取出；未代入或旧记录没有记下姓名时为空
     */
    @Schema(title = "代入成员", description = "代入时被代入成员的姓名，未代入时为空。")
    private String effectiveUserName;

    /**
     * 会话到期时间：登录和刷新时为新会话的到期时间，会话过期时为原本的到期时间
     */
    @Schema(title = "会话到期时间", description = "登录和刷新时为新会话的到期时间，会话过期时为原本的到期时间。")
    private Instant sessionExpiredAt;

    /**
     * 会话撤销原因，取 {@code LoginSessionRevokeReason} 的名称
     */
    @Schema(title = "撤销原因")
    private String revokeReason;

    /**
     * 顶替旧会话的新会话 ID
     */
    @Schema(title = "顶替后的会话")
    private String replacedBySessionId;

    /**
     * 被顶替会话的客户端 IP
     */
    @Schema(title = "被顶替会话 IP")
    private String replacedSessionClientIp;

    /**
     * 被顶替会话的创建时间
     */
    @Schema(title = "被顶替会话创建时间")
    private Instant replacedSessionCreatedAt;

    /**
     * 检测到令牌复用后撤销的会话数
     */
    @Schema(title = "撤销的会话数")
    private Integer revokedSessionCount;

    /**
     * 代入会话的到期时间
     */
    @Schema(title = "代入到期时间")
    private Instant impersonationExpiredAt;

    /**
     * 代入结束时的状态编码，取 ImpersonationStatus 的 code
     */
    @Schema(title = "代入结束状态")
    private Integer impersonationEndStatus;

    /**
     * 上下文 jsonb 原文
     */
    @Schema(title = "上下文", description = "上下文 jsonb 原文。")
    private String context;

    /**
     * 来源 IP
     */
    @Schema(title = "来源 IP", description = "客户端 IP。")
    private String clientIp;

    /**
     * IP 归属地
     */
    @Schema(title = "IP 归属地", description = "来源 IP 归属地。")
    private String clientRegion;

}
