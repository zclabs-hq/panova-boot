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
import cn.zclabs.panova.common.util.FlagUtils;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 字典项领域实体
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@Setter
@SuperBuilder
public class SysDictItem extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 4392669356988304616L;

    /**
     * 所属字典 ID
     */
    private Long dictId;

    /**
     * 冗余字典编码，应与 sys_dict.code 保持一致
     */
    private String dictCode;

    /**
     * 展示文本
     */
    private String label;

    /**
     * 字典值（统一字符串存储）
     */
    private String value;

    /**
     * 描述
     */
    private String description;

    /**
     * 扩展 JSON 字符串（如 en-US、color、icon 等前端展示属性）
     */
    private String extra;

    /**
     * 是否系统内置：0-否 1-是
     */
    private Integer builtin;

    /**
     * 排序值
     */
    private Integer sort;

    /**
     * 状态：0-禁用 1-启用
     */
    private Integer status;

    /**
     * 判断是否为系统内置字典项
     *
     * @return {@code boolean} true 表示内置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public boolean isBuiltin() {
        return FlagUtils.isTrue(this.builtin);
    }
}
