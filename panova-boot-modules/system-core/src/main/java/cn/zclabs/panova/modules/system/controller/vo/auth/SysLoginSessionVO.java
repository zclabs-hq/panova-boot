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
import cn.zclabs.panova.common.enums.WorkspaceType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.time.Instant;

/**
 * 登录会话响应对象：不暴露 token hash，仅返回会话归属、设备指纹与生命周期供管理端展示与审计
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Getter
@Setter
@SuperBuilder
@Schema(title = "登录会话", description = "用户登录会话的归属、终端、状态和活跃时间。")
public class SysLoginSessionVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = -4827361029471038512L;

    /**
     * 会话所属用户ID
     */
    @Schema(title = "会话所属用户 ID", description = "用于标识会话所属用户的唯一编号。")
    private Long userId;

    /**
     * 会话所属租户ID；平台会话为 null
     */
    @Schema(title = "会话所属租户 ID", description = "会话所属租户ID，平台会话为 null。")
    private Long tenantId;

    /**
     * 会话所属租户成员关系ID
     */
    @Schema(title = "会话所属租户成员关系 ID", description = "用于标识会话所属租户成员关系的唯一编号。")
    private Long tenantUserId;

    /**
     * 会话所属用户登录账号，由应用服务按 {@code userId} 关联用户聚合回填
     */
    @Schema(title = "会话所属用户登录账号", description = "登录会话所属用户使用的登录账号。", example = "zhangsan")
    private String account;

    /**
     * 会话所属用户真实姓名
     */
    @Schema(title = "会话所属用户真实姓名", description = "登录会话所属用户登记的真实姓名。", example = "张三")
    private String realName;

    /**
     * 会话所属用户昵称
     */
    @Schema(title = "会话所属用户昵称", description = "登录会话所属用户在系统中展示的昵称。", example = "小张")
    private String nickname;

    /**
     * 会话上下文类型，取 {@link WorkspaceType} 的 code：平台或租户
     */
    @Schema(title = "会话上下文类型", description = "会话当前所在的工作区：1 表示平台后台，2 表示租户工作区。", example = "2")
    private Integer contextType;

    /**
     * 登录端类型：WEB / MOBILE_APP / PDA_APP
     */
    @Schema(title = "登录端类型", description = "创建会话时使用的 Web、移动端或 PDA 端类型。", example = "WEB")
    private String loginDevice;

    /**
     * 登录时客户端 IP
     */
    @Schema(title = "登录时客户端 IP", description = "创建登录会话时记录的客户端 IP 地址。", example = "203.0.113.1")
    private String clientIp;

    /**
     * 登录时 IP 归属地
     */
    @Schema(title = "登录时 IP 归属地", description = "创建登录会话时解析出的客户端 IP 归属地。", example = "中国|上海|上海|电信")
    private String clientRegion;

    /**
     * 登录时浏览器 User-Agent
     */
    @Schema(title = "登录时浏览器 User-Agent", description = "登录时浏览器 User-Agent。")
    private String userAgent;

    /**
     * 会话状态：1-ACTIVE 0-REVOKED 2-EXPIRED
     */
    @Schema(title = "会话状态", description = "会话状态：1 表示 ACTIVE，0 表示 REVOKED，2 表示 EXPIRED。", example = "1")
    private Integer status;

    /**
     * 最近一次活跃时间
     */
    @Schema(title = "最近一次活跃时间", description = "登录会话最近一次处理请求的时间。")
    private Instant lastActiveAt;

    /**
     * 会话预计过期时间
     */
    @Schema(title = "会话预计过期时间", description = "当前登录会话预计失效的时间。")
    private Instant expiredAt;

    /**
     * 吊销时间
     */
    @Schema(title = "吊销时间", description = "吊销时间，非 ACTIVE 时填写。")
    private Instant revokedAt;

    /**
     * 吊销原因
     */
    @Schema(title = "吊销原因", description = "吊销原因：LOGOUT / KICKED / REUSE_DETECTED / REPLACED / TENANT_DISABLED / TENANT_MEMBER_REMOVED / TENANT_MEMBER_DISABLED 等。")
    private String revokeReason;

    /**
     * 是否为当前请求所用会话：由服务端按当前访问令牌哈希比对得出，供前端标记“当前设备”并禁用下线自身
     */
    @Schema(title = "当前会话标记", description = "接口返回的是否为当前请求所用会话。", example = "false")
    private Boolean current;
}
