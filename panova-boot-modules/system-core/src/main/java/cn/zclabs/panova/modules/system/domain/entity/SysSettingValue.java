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
import cn.zclabs.panova.modules.system.api.enums.SettingScope;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 设置取值领域实体
 * <p>
 * 平台取值固定 {@code (scope_type=0, scope_id=0)}；租户取值固定 {@code (scope_type=1, scope_id=tenant_id)}
 * 不参与 {@code TenantLine} 自动过滤，由设置取值服务显式按 {@code (scope_type, scope_id)} 读取
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysSettingValue extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 7153533738301028916L;

    /**
     * 平台取值固定使用的 scopeId 值（0）
     */
    public static final long PLATFORM_SCOPE_ID = 0L;

    /**
     * 取值归属：0-平台 1-租户
     */
    private Integer scopeType;

    /**
     * 取值归属 ID
     */
    private Long scopeId;

    /**
     * 设置 key
     */
    private String settingKey;

    /**
     * 取值字符串
     */
    private String settingValue;

    /**
     * 状态
     */
    private Integer status;

    /**
     * 构造平台级取值实体
     *
     * @param settingKey   设置 key
     * @param settingValue 取值字符串
     * @return {@link SysSettingValue} 平台级取值实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public static SysSettingValue ofPlatform(String settingKey, String settingValue) {
        return SysSettingValue.builder()
            .scopeType(SettingScope.PLATFORM.getCode())
            .scopeId(PLATFORM_SCOPE_ID)
            .settingKey(settingKey)
            .settingValue(settingValue)
            .status(CommonStatus.ENABLED.getCode())
            .build();
    }

    /**
     * 构造租户级取值实体
     *
     * @param tenantId     租户 ID
     * @param settingKey   设置 key
     * @param settingValue 取值字符串
     * @return {@link SysSettingValue} 租户级取值实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public static SysSettingValue ofTenant(Long tenantId, String settingKey, String settingValue) {
        return SysSettingValue.builder()
            .scopeType(SettingScope.TENANT.getCode())
            .scopeId(tenantId)
            .settingKey(settingKey)
            .settingValue(settingValue)
            .status(CommonStatus.ENABLED.getCode())
            .build();
    }
}
