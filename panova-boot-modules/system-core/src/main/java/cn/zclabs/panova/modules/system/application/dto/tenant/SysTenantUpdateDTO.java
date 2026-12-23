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
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;

/**
 * 租户更新请求对象，只包含允许修改的基本信息；租户状态通过专用接口修改
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Getter
@Setter
@Schema(title = "租户更新请求", description = "用于提交租户的更新信息。")
public class SysTenantUpdateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -8999300392587299444L;

    /**
     * 租户ID
     */
    @NotNull(message = "{system.tenant.validation.id.required}")
    @Schema(title = "租户 ID", description = "用于标识租户的唯一编号。", example = "1888888888888888888")
    private Long id;

    /**
     * 乐观锁版本号
     */
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号", description = "更新数据时携带的乐观锁版本号，用于识别并发修改。", example = "1")
    private Integer version;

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
     * 租户描述
     */
    @Size(max = 256, message = "{system.tenant.validation.description.max-length}")
    @Schema(title = "租户描述", description = "对租户业务用途或背景的补充说明。", example = "演示用租户")
    private String description;

    /**
     * 订阅套餐 ID
     */
    @NotNull(message = "{system.tenant.validation.plan.required}")
    @Schema(title = "订阅套餐 ID", description = "租户当前或待切换的套餐 ID，切换时必须启用；切换套餐不会自动重置已开通菜单")
    private Long planId;

    /**
     * 到期日期
     */
    @Schema(title = "到期日期", description = "租户订阅服务的到期日期。", example = "2027-12-31")
    private LocalDate expiredDate;

    /**
     * 新文件使用的存储标识，为空时使用平台默认存储
     */
    @Size(max = 64, message = "{system.tenant.validation.file-storage-code.max-length}")
    @Schema(title = "文件存储", description = "租户新上传文件使用的存储标识，为空时使用平台默认存储。", example = "local-primary")
    private String fileStorageCode;
}
