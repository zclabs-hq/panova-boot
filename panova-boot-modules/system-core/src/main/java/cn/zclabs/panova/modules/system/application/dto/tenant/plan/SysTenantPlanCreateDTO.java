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

package cn.zclabs.panova.modules.system.application.dto.tenant.plan;

import cn.zclabs.panova.common.util.JsonUtils;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;
import tools.jackson.databind.JsonNode;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 租户套餐创建请求
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Getter
@Setter
@Schema(title = "创建租户套餐", description = "创建套餐时提交的菜单模板、默认配额和有效期设置")
public class SysTenantPlanCreateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 7274916399504609070L;

    /**
     * 套餐编码
     */
    @Schema(title = "套餐编码", description = "全局唯一的套餐编码，仅允许字母、数字、下划线和短横线")
    @NotBlank(message = "{common.validation.value.required}")
    @Size(max = 64, message = "{common.validation.text.too-long}")
    @Pattern(regexp = "[a-zA-Z0-9_-]+", message = "{system.tenant-plan.validation.code}")
    private String code;

    /**
     * 套餐名称
     */
    @Schema(title = "套餐名称", description = "套餐列表和租户订阅信息中展示的名称")
    @NotBlank(message = "{common.validation.value.required}")
    @Size(max = 64, message = "{common.validation.text.too-long}")
    private String name;

    /**
     * 套餐说明
     */
    @Schema(title = "套餐说明", description = "对套餐用途或服务范围的补充说明")
    @Size(max = 256, message = "{common.validation.text.too-long}")
    private String description;

    /**
     * 开通菜单模板
     */
    @Schema(title = "开通菜单模板", description = "租户域的菜单 ID 列表，保存时补齐父级，供创建租户或按套餐重置菜单时使用；更新模板不会自动重置租户已开通菜单")
    @NotNull(message = "{common.validation.value.required}")
    private List<Long> menuIds = List.of();

    /**
     * 配额，负一不限、零无额度
     */
    @Schema(title = "配额", description = "按配额编码配置整数，缺少项表示不限；-1 表示不限，0 表示无额度，正数表示上限，各项不接受 null")
    @NotNull(message = "{common.validation.value.required}")
    private JsonNode quotas = JsonUtils.newObjectNode();

    /**
     * 默认有效天数，空表示长期
     */
    @Schema(title = "默认有效天数", description = "创建租户时使用的默认有效天数，创建当天计为第 1 天；为空表示不限期")
    @Min(value = 1, message = "{system.tenant-plan.validation.days}")
    private Integer defaultDays;

    /**
     * 到期宽限天数
     */
    @Schema(title = "到期宽限天数", description = "订阅到期后仍可进入租户的天数，范围 0 至 3650，0 表示无宽限期")
    @NotNull(message = "{common.validation.value.required}")
    @Min(value = 0, message = "{system.tenant-plan.validation.days}")
    @Max(value = 3650, message = "{system.tenant-plan.validation.days}")
    private Integer graceDays = 0;

    /**
     * 排序
     */
    @Schema(title = "排序", description = "套餐按此值升序排列，相同时按套餐 ID 升序排列")
    @NotNull(message = "{common.validation.value.required}")
    private Integer sort = 0;

    /**
     * 启用状态
     */
    @Schema(title = "启用状态", description = "0 表示停用，1 表示启用；停用后不可新分配，已关联租户仍可使用")
    @NotNull(message = "{common.validation.value.required}")
    private Integer status = 1;

}
