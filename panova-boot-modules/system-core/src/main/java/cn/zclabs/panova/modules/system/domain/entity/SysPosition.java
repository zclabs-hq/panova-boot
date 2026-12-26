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
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 岗位领域实体
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysPosition extends BaseEntity {

    @Serial
    private static final long serialVersionUID = -6168557260323530070L;

    /**
     * 岗位名称
     */
    private String name;

    /**
     * 岗位编码，全局唯一
     */
    private String code;

    /**
     * 岗位简称
     */
    private String abbr;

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
     * 判断岗位是否启用
     *
     * @return {@code boolean} true 表示启用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public boolean isEnabled() {
        return CommonStatus.ENABLED.matches(this.status);
    }
}
