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

package cn.zclabs.panova.modules.system.controller.vo.user;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.io.Serializable;

/**
 * 平台侧查看用户所属租户的响应对象：展示某账号已加入的租户及其生命周期状态，供平台管理员判断归属
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@SuperBuilder
@Schema(title = "用户所属租户", description = "用户已加入租户的名称、状态和成员信息。")
public class SysPlatformUserTenantVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 6820417395028461739L;

    /**
     * 租户ID
     */
    @Schema(title = "租户 ID", description = "用于标识租户的唯一编号。", example = "1888888888888888888")
    private Long tenantId;

    /**
     * 租户名称（简称）
     */
    @Schema(title = "租户名称", description = "接口返回的租户名称（简称）。", example = "示例租户")
    private String tenantName;

    /**
     * 租户全称
     */
    @Schema(title = "租户全称", description = "租户登记使用的完整名称。", example = "示例租户有限责任公司")
    private String tenantFullName;

    /**
     * 租户编码
     */
    @Schema(title = "租户编码", description = "用于识别租户的业务编码。", example = "demo_tenant")
    private String tenantCode;

    /**
     * 租户生命周期状态：0-禁用 1-启用 2-归档
     */
    @Schema(title = "租户状态", description = "租户状态：0 表示禁用，1 表示启用，2 表示归档。", example = "1")
    private Integer tenantStatus;

    /**
     * 租户是否已过订阅到期日
     */
    @Schema(title = "租户是否已到期", description = "租户订阅是否已经超过到期日期。", example = "false")
    private Boolean expired;
}
