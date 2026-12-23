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
 * 一张表格中已开放的筛选字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysTableFilterField extends BaseEntity {

    @Serial
    private static final long serialVersionUID = -2718028245617033364L;

    /**
     * 基础筛选栏的默认宽度档位，未配置默认宽度或最大宽度时都取这个值
     */
    public static final int DEFAULT_BASIC_BAR_WIDTH = 2;

    /**
     * 表格标识
     */
    private String tableKey;

    /**
     * 候选字段标识
     */
    private String fieldKey;

    /**
     * 页面展示名称
     */
    private String fieldName;

    /**
     * 国际化资源键
     */
    private String i18nKey;

    /**
     * 值编辑类型
     */
    private String valueKind;

    /**
     * 允许操作符的 JSON 数组
     */
    private String allowedOperators;

    /**
     * 新增规则时使用的默认操作符
     */
    private String defaultOperator;

    /**
     * 选项来源类型
     */
    private String valueSource;

    /**
     * 字典编码
     */
    private String valueSourceKey;

    /**
     * 是否开放为筛选条件
     */
    private Integer filterActive;

    /**
     * 基础筛选栏是否默认展示
     */
    private Integer basicBarVisible;

    /**
     * 基础筛选栏是否不可移除
     */
    private Integer basicBarPinned;

    /**
     * 是否必须提供查询条件：0-否 1-是
     */
    private Integer queryRequired;

    /**
     * 基础筛选栏默认宽度档位，只允许 1 到 4
     */
    private Integer basicBarWidth;

    /**
     * 基础筛选栏最大宽度档位，不得小于默认宽度
     */
    private Integer basicBarMaxWidth;

    /**
     * 默认筛选值 JSON
     */
    private String defaultValue;

    /**
     * 配置列表展示顺序
     */
    private Integer displayOrder;

    /**
     * 提交位置：FILTER / QUERY
     */
    private String submitTarget;
}
