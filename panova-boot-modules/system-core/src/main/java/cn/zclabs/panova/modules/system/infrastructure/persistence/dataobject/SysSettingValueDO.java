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

import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTracked;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 设置取值数据对象，映射 sys_setting_value 表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@Setter
@TenantIgnoreTable
@ChangeTracked
@TableName(value = "sys_setting_value", excludeProperty = {"tenantId"})
public class SysSettingValueDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = 3719283457120938472L;

    /**
     * 取值归属：0-平台 1-租户
     */
    private Integer scopeType;

    /**
     * 取值归属 ID：平台固定 0，租户为 tenant_id
     */
    private Long scopeId;

    /**
     * 设置 key
     */
    private String settingKey;

    /**
     * 取值字符串（JSON 类型亦按字符串保存）
     */
    private String settingValue;

    /**
     * 状态：0-禁用 1-启用
     */
    private Integer status;
}
