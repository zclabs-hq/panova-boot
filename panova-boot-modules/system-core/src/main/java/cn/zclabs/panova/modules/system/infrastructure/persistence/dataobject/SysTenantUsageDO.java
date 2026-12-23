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

package cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject;

import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

/**
 * 租户配额运行数据，所有查询显式限定租户
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Getter
@Setter
@TenantIgnoreTable
@TableName("sys_tenant_usage")
public class SysTenantUsageDO {
    /**
     * 主键 ID
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 配额编码
     */
    private String quotaCode;

    /**
     * 上海时区月份
     */
    private String period;

    /**
     * 已用量
     */
    private long used;

    /**
     * 所属租户
     */
    private Long tenantId;

    /**
     * 更新时间
     */
    private java.time.Instant updatedAt;

}
