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
import cn.zclabs.panova.common.util.FlagUtils;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 角色领域实体
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysRole extends BaseEntity {

    @Serial
    private static final long serialVersionUID = -4291563233876225221L;

    /**
     * 角色名称
     */
    private String name;

    /**
     * 角色编码，全局唯一，用于权限标识
     */
    private String code;

    /**
     * 描述
     */
    private String description;

    /**
     * 排序值
     */
    private Integer sort;

    /**
     * 状态：0-禁用 1-启用
     */
    private Integer status;

    /**
     * 是否系统内置：0-否 1-是（内置角色禁止删除与修改编码）
     */
    private Integer builtin;

    /**
     * 判断角色是否启用
     *
     * @return {@code boolean} true 表示启用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean isEnabled() {
        return CommonStatus.ENABLED.matches(this.status);
    }

    /**
     * 判断是否为系统内置角色
     *
     * @return {@code boolean} true 表示内置角色
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean isBuiltin() {
        return FlagUtils.isTrue(this.builtin);
    }
}
