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

package cn.zclabs.panova.modules.system.controller.vo.tenant.plan;

import cn.zclabs.panova.common.core.BaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import tools.jackson.databind.JsonNode;

import java.io.Serial;
import java.util.List;

/**
 * 租户套餐响应
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@Schema(title = "租户套餐", description = "套餐的菜单模板、默认配额、有效期和启用状态")
public class SysTenantPlanVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = 5881506587139091593L;

    /**
     * 套餐编码
     */
    @Schema(title = "套餐编码", description = "系统内唯一的套餐业务编码")
    private String code;

    /**
     * 套餐名称
     */
    @Schema(title = "套餐名称", description = "套餐列表和租户订阅信息中展示的名称")
    private String name;

    /**
     * 套餐说明
     */
    @Schema(title = "套餐说明", description = "对套餐用途或服务范围的补充说明")
    private String description;

    /**
     * 开通菜单模板
     */
    @Schema(title = "开通菜单模板", description = "已补齐父级的租户域菜单 ID 列表，供创建租户或按套餐重置菜单时使用")
    private List<Long> menuIds;

    /**
     * 配额，负一不限、零无额度
     */
    @Schema(title = "配额", description = "按配额编码返回默认上限，缺少项或 -1 表示不限，0 表示无额度，正数表示上限")
    private JsonNode quotas;

    /**
     * 默认有效天数，空表示长期
     */
    @Schema(title = "默认有效天数", description = "创建租户时使用的默认有效天数，创建当天计为第 1 天；为空表示不限期")
    private Integer defaultDays;

    /**
     * 到期宽限天数
     */
    @Schema(title = "到期宽限天数", description = "订阅到期后仍可进入租户的天数，0 表示无宽限期")
    private Integer graceDays;

    /**
     * 排序
     */
    @Schema(title = "排序", description = "套餐按此值升序排列，相同时按套餐 ID 升序排列")
    private Integer sort;

    /**
     * 启用状态
     */
    @Schema(title = "启用状态", description = "0 表示停用，1 表示启用；停用套餐仍对已关联租户生效")
    private Integer status;

}
