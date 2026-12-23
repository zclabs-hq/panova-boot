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
import cn.zclabs.panova.common.enums.CommonStatus;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 设置组的默认值和字段访问策略，同一 key 在未删除记录中全局唯一
 * field_access 限制租户值修改范围，接口权限由 RBAC 控制
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@Setter
@SuperBuilder
public class SysSettingDefinition extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 5486385929027675377L;

    /**
     * 设置 key
     */
    private String settingKey;

    /**
     * 设置分组
     */
    private String settingGroup;

    /**
     * 默认值
     */
    private String defaultValue;

    /**
     * 敏感等级
     */
    private Integer sensitiveLevel;

    /**
     * 字段访问策略 JSON
     */
    private String fieldAccess;

    /**
     * 状态
     */
    private Integer status;

    /**
     * 判断设置项是否未处于启用状态
     *
     * @return {@code boolean} 状态不是启用时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public boolean isDisabled() {
        return !CommonStatus.ENABLED.matches(this.status);
    }

}
