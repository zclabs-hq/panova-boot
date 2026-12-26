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
import cn.zclabs.panova.modules.system.domain.valueobject.TenantQuotas;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.util.List;

/**
 * 租户套餐实体
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysTenantPlan extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 539747455891273111L;

    /**
     * 套餐编码
     */
    private String code;

    /**
     * 套餐名称
     */
    private String name;

    /**
     * 套餐说明
     */
    private String description;

    /**
     * 开通菜单模板
     */
    private List<Long> menuIds;

    /**
     * 配额，负一不限、零无额度
     */
    private TenantQuotas quotas;

    /**
     * 默认有效天数，空表示长期
     */
    private Integer defaultDays;

    /**
     * 到期宽限天数
     */
    private Integer graceDays;

    /**
     * 排序
     */
    private Integer sort;

    /**
     * 启用状态
     */
    private Integer status;

}
