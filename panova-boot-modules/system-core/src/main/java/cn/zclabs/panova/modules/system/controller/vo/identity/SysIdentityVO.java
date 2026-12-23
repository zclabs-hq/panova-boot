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

package cn.zclabs.panova.modules.system.controller.vo.identity;

import cn.zclabs.panova.common.core.BaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.time.Instant;

/**
 * 登录身份响应对象：不暴露 {@code credential} 凭据密文，仅返回身份标识与状态
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Getter
@Setter
@SuperBuilder
@Schema(title = "登录身份", description = "用户的一种登录身份及其验证、启用状态。")
public class SysIdentityVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = 6582013479205164873L;

    /**
     * 用户ID
     */
    @Schema(title = "用户 ID", description = "用于标识用户的唯一编号。")
    private Long userId;

    /**
     * 登录身份类型，如 ACCOUNT、PHONE、EMAIL
     */
    @Schema(title = "登录身份类型", description = "登录标识采用的账号、手机号或邮箱类型。", example = "ACCOUNT")
    private String identityType;

    /**
     * 登录标识，如账号、手机号、邮箱
     */
    @Schema(title = "登录标识", description = "登录身份对应的账号、手机号或邮箱。", example = "admin")
    private String identifier;

    /**
     * 第三方账号昵称
     */
    @Schema(title = "第三方账号昵称", description = "扫码绑定的第三方账号昵称，邮箱和手机号为空。")
    private String displayName;

    /**
     * 是否已验证：0-未验证 1-已验证
     */
    @Schema(title = "是否已验证", description = "是否已验证：0 表示未验证，1 表示已验证。", example = "1")
    private Integer verifiedFlag;

    /**
     * 完成验证或绑定的时间
     */
    @Schema(title = "验证时间", description = "完成验证或绑定的时间。")
    private Instant verifiedAt;

    /**
     * 身份状态：0-禁用 1-启用
     */
    @Schema(title = "身份状态", description = "身份状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;
}
