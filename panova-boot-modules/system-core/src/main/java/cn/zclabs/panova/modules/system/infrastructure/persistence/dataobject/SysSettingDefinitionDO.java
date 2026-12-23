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
 * 设置项定义数据对象，映射 sys_setting_definition 表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@Setter
@TenantIgnoreTable
@ChangeTracked
@TableName(value = "sys_setting_definition", excludeProperty = {"tenantId"})
public class SysSettingDefinitionDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = 4671238095412375893L;

    /**
     * 设置 key，稳定编码，建议点分命名
     */
    private String settingKey;

    /**
     * 设置分组
     */
    private String settingGroup;

    /**
     * 敏感等级：0-普通 1-安全相关
     */
    private Integer sensitiveLevel;

    /**
     * 默认值（强类型设置按 JSON 字符串保存）
     */
    private String defaultValue;

    /**
     * 字段访问策略 JSON
     */
    private String fieldAccess;

    /**
     * 状态：0-禁用 1-启用
     */
    private Integer status;
}
