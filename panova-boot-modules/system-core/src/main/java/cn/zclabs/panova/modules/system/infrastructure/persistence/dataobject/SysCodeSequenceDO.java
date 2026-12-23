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

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * 编码计数数据对象，映射 sys_code_sequence 表
 * <p>
 * 取号 SQL 显式写入租户列，排除统一租户条件，读取时由仓储实现限定工作区；无逻辑删除和乐观锁
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Getter
@Setter
@TenantIgnoreTable
@TableName("sys_code_sequence")
public class SysCodeSequenceDO implements Serializable {

    @Serial
    private static final long serialVersionUID = 2615374470928113841L;

    /**
     * 主键（雪花算法）
     */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 规则编码
     */
    private String ruleCode;

    /**
     * 周期值
     */
    private String periodValue;

    /**
     * 维度键
     */
    private String dimKey;

    /**
     * 已发出的最大流水值
     */
    private Long currentValue;

    /**
     * 租户 ID，平台为空
     */
    private Long tenantId;

    /**
     * 创建时间
     */
    private Instant createdAt;

    /**
     * 更新时间
     */
    private Instant updatedAt;
}
