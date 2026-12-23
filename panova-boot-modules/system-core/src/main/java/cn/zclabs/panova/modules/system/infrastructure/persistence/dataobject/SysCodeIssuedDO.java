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
 * 已发编号数据对象，映射 sys_code_issued 表
 * <p>
 * 登记 SQL 显式写入租户列，排除统一租户条件；表只插入，无逻辑删除和乐观锁
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Getter
@Setter
@TenantIgnoreTable
@TableName("sys_code_issued")
public class SysCodeIssuedDO implements Serializable {

    @Serial
    private static final long serialVersionUID = 7390512047182655031L;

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
     * 已发出的编号
     */
    private String codeValue;

    /**
     * 租户 ID，平台为空
     */
    private Long tenantId;

    /**
     * 发出时间
     */
    private Instant issuedAt;
}
