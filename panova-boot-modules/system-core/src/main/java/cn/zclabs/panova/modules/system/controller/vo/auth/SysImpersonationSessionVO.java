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

package cn.zclabs.panova.modules.system.controller.vo.auth;

import cn.zclabs.panova.common.core.BaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.time.Instant;

/**
 * 平台代入审计响应对象：用于平台后台审计列表 / 详情，不暴露 token 哈希，仅返回归属、理由、设备指纹与生命周期
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Getter
@Setter
@SuperBuilder
@Schema(title = "平台代入审计", description = "一次平台管理员代入用户操作的完整审计记录。")
public class SysImpersonationSessionVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = -7820531928401756931L;

    /**
     * 发起人用户ID
     */
    @Schema(title = "发起人用户 ID", description = "用于标识发起人用户的唯一编号。")
    private Long actorUserId;

    /**
     * 发起人账号
     */
    @Schema(title = "发起人账号", description = "发起代入操作的管理员登录账号。")
    private String actorAccount;

    /**
     * 发起人真实姓名
     */
    @Schema(title = "发起人真实姓名", description = "发起代入操作的管理员真实姓名。")
    private String actorRealName;

    /**
     * 目标用户ID
     */
    @Schema(title = "目标用户 ID", description = "用于标识目标用户的唯一编号。")
    private Long targetUserId;

    /**
     * 目标账号
     */
    @Schema(title = "目标账号", description = "被代入用户使用的登录账号。")
    private String targetAccount;

    /**
     * 目标真实姓名
     */
    @Schema(title = "目标真实姓名", description = "被代入用户在系统中登记的真实姓名。")
    private String targetRealName;

    /**
     * 目标租户ID
     */
    @Schema(title = "目标租户 ID", description = "用于标识目标租户的唯一编号。")
    private Long targetTenantId;

    /**
     * 目标租户名称
     */
    @Schema(title = "目标租户名称", description = "用于展示和识别目标租户的名称。")
    private String targetTenantName;

    /**
     * 目标用户在目标租户的成员关系ID
     */
    @Schema(title = "目标用户在目标租户的成员关系 ID", description = "用于标识目标用户在目标租户的成员关系的唯一编号。")
    private Long targetTenantUserId;

    /**
     * 代入理由
     */
    @Schema(title = "代入理由", description = "代入理由（必填，1~256 字符）。")
    private String reason;

    /**
     * 发起代入时的客户端 IP
     */
    @Schema(title = "发起代入时的客户端 IP", description = "发起代入操作时记录的客户端 IP 地址。", example = "203.0.113.1")
    private String clientIp;

    /**
     * 发起代入时的 IP 归属地
     */
    @Schema(title = "发起代入时的 IP 归属地", description = "发起代入操作时解析出的客户端 IP 归属地。", example = "中国|上海|上海|电信")
    private String clientRegion;

    /**
     * 发起代入时的浏览器 User-Agent
     */
    @Schema(title = "发起代入时的浏览器 User-Agent", description = "发起代入时的浏览器 User-Agent。")
    private String userAgent;

    /**
     * 代入状态：1-ACTIVE 0-ENDED 2-EXPIRED
     */
    @Schema(title = "代入状态", description = "代入状态：1 表示 ACTIVE，0 表示 ENDED，2 表示 EXPIRED。", example = "1")
    private Integer status;

    /**
     * 代入开始时间
     */
    @Schema(title = "代入开始时间", description = "平台管理员开始代入目标用户的时间。")
    private Instant startedAt;

    /**
     * 代入期间最近一次记录请求信息的时间
     */
    @Schema(title = "代入期间最近一次请求审计落地时间", description = "代入期间最近一次请求审计落地时间。")
    private Instant lastAuditedAt;

    /**
     * 代入退出时间
     */
    @Schema(title = "代入退出时间", description = "代入退出时间，非 ACTIVE 时填写。")
    private Instant endedAt;

    /**
     * 退出原因
     */
    @Schema(title = "退出原因", description = "退出原因：LOGOUT / EXPIRED / FORCE_REVOKED 等。")
    private String endReason;
}
