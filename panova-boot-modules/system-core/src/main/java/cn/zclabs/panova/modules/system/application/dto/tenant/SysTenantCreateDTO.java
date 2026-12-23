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

package cn.zclabs.panova.modules.system.application.dto.tenant;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;

/**
 * 租户创建请求对象；{@code SysTenantCreationService} 会创建租户、所有者成员关系和内置角色，并按套餐开通菜单
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Getter
@Setter
@Schema(title = "租户创建请求", description = "用于提交租户的创建信息。")
public class SysTenantCreateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -7338845342457460701L;

    /**
     * 租户名称（简称）
     */
    @NotBlank(message = "{system.tenant.validation.name.required}")
    @Size(max = 64, message = "{system.tenant.validation.name.max-length}")
    @Schema(title = "租户名称", description = "租户在列表、导航等界面中展示的简称。", example = "示例租户")
    private String name;

    /**
     * 租户全称；必填且全局唯一，用于正式抬头等需要完整名称的场景
     */
    @NotBlank(message = "{system.tenant.validation.full-name.required}")
    @Size(max = 128, message = "{system.tenant.validation.full-name.max-length}")
    @Schema(title = "租户全称", description = "租户登记使用的完整名称。", example = "示例租户有限责任公司")
    private String fullName;

    /**
     * 租户编码，留空时由系统生成
     */
    @Size(max = 64, message = "{system.tenant.validation.code.max-length}")
    @Schema(title = "租户编码", description = "留空时自动生成，创建后不可修改。", example = "TN20260001")
    private String code;

    /**
     * 租户描述
     */
    @Size(max = 256, message = "{system.tenant.validation.description.max-length}")
    @Schema(title = "租户描述", description = "对租户业务用途或背景的补充说明。", example = "演示用租户")
    private String description;

    /**
     * 所有者用户 ID；必须是已有且有效的用户，可以同时拥有平台角色或加入其他租户，不能重复加入同一租户
     */
    @NotNull(message = "{system.tenant.validation.owner.required}")
    @Schema(title = "所有者用户 ID", description = "用于标识所有者用户的唯一编号。", example = "1888888888888888888")
    private Long ownerUserId;

    /**
     * 订阅套餐 ID
     */
    @NotNull(message = "{system.tenant.validation.plan.required}")
    @Schema(title = "订阅套餐 ID", description = "分配给新租户的启用套餐 ID，提供初始菜单和默认配额")
    private Long planId;

    /**
     * 到期日期；NULL 表示无期限
     */
    @Schema(title = "到期日期", description = "到期当日仍有效；为空表示不限期，前端按套餐默认有效天数预填", example = "2027-12-31")
    private LocalDate expiredDate;

    /**
     * 新文件使用的存储标识，为空时使用平台默认存储
     */
    @Size(max = 64, message = "{system.tenant.validation.file-storage-code.max-length}")
    @Schema(title = "文件存储", description = "租户新上传文件使用的存储标识，为空时使用平台默认存储。", example = "local-primary")
    private String fileStorageCode;
}
