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
 * 用户表格列布局数据对象，映射 sys_user_table_layout 表
 * <p>
 * 平台后台 {@code tenant_id} 为 {@code NULL}，租户工作区保存具体租户 ID；保留 {@code @TenantIgnoreTable}，
 * 所有查询与写入均由 Mapper 显式限定用户、工作区作用域、表格标识与有效状态
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-27
 */
@Getter
@Setter
@TenantIgnoreTable
@TableName("sys_user_table_layout")
public class SysUserTableLayoutDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = 7284650918273465019L;

    /**
     * 所属用户 ID
     */
    private Long userId;

    /**
     * 表格稳定标识，等于前端 tableKey
     */
    private String tableKey;

    /**
     * 列布局快照 JSON（列顺序、列宽、显隐、固定）
     */
    private String layout;

}
