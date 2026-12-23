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

import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 用户个人工作台卡片布局数据对象，映射 sys_user_dashboard_layout 表
 * <p>
 * 平台后台与各租户工作区各自保存一份布局，由仓储显式按 {@code (user_id, workspace_type, COALESCE(tenant_id, 0))} 读写，
 * 因此标注 {@code @TenantIgnoreTable} 且不启用数据变更追踪
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Getter
@Setter
@TenantIgnoreTable
@TableName("sys_user_dashboard_layout")
public class SysUserDashboardLayoutDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = -3918472650182937461L;

    /**
     * 所属用户 ID
     */
    private Long userId;

    /**
     * 工作区类型编码：1 表示平台后台，2 表示租户工作区
     */
    private Integer workspaceType;

    /**
     * 工作台卡片有序布局 JSONB 文本
     */
    private String layoutConfig;
}
