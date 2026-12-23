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
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 一个用户在指定使用环境保存的表格视图
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-20
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysUserTableView extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 2820916695304170823L;

    /**
     * 保存视图的用户 ID
     */
    private Long userId;

    /**
     * 租户 ID，平台后台为 null
     */
    private Long tenantId;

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
