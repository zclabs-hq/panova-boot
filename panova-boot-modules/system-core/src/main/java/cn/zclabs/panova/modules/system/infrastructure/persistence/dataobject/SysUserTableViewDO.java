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
import cn.zclabs.panova.infrastructure.persistence.mybatis.JsonbStringTypeHandler;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.type.JdbcType;

import java.io.Serial;

/**
 * 用户保存视图的数据对象，租户条件由仓储显式附加
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-20
 */
@Getter
@Setter
@TenantIgnoreTable
@TableName(value = "sys_user_table_view", autoResultMap = true)
public class SysUserTableViewDO extends BaseDO {

    /**
     * 序列化版本号
     */
    @Serial
    private static final long serialVersionUID = -3989486966054032490L;

    /**
     * 保存视图的用户 ID
     */
    private Long userId;

    /**
     * 表格标识
     */
    private String tableKey;

    /**
     * 视图名称
     */
    private String name;

    /**
     * 视图类型：BASIC / ADVANCED
     */
    private String viewType;

    /**
     * 带协议版本的筛选与排序快照
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String viewConfig;

    /**
     * 是否为当前表格的默认视图
     */
    private Integer defaultFlag;

    /**
     * 视图展示顺序
     */
    private Integer sort;
}
