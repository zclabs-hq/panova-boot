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

package cn.zclabs.panova.modules.system.application.dto.table.filter;

import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.filter.FilterOptionType;
import cn.zclabs.panova.common.filter.FilterSubmitTarget;

import java.util.List;

/**
 * 筛选字段创建与更新命令共享的可配置属性
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
public interface SysTableFilterFieldCommand {

    /**
     * 返回本次开放的操作符
     *
     * @return {@link List} 操作符列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    List<FilterOperator> getAllowedOperators();

    /**
     * 返回默认操作符
     *
     * @return {@link FilterOperator} 默认操作符
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    FilterOperator getDefaultOperator();

    /**
     * 返回选项来源类型
     *
     * @return {@link FilterOptionType} 选项来源类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    FilterOptionType getValueSource();

    /**
     * 返回字典或业务选项编码
     *
     * @return {@link String} 选项编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    String getValueSourceKey();

    /**
     * 返回默认筛选值
     *
     * @return {@link Object} 默认筛选值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    Object getDefaultValue();

    /**
     * 返回展示名称
     *
     * @return {@link String} 展示名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    String getFieldName();

    /**
     * 返回国际化资源键
     *
     * @return {@link String} 国际化资源键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    String getI18nKey();

    /**
     * 返回是否开放为筛选条件
     *
     * @return {@link Integer} 筛选启停标记
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    Integer getFilterActive();

    /**
     * 返回基础筛选栏是否默认展示
     *
     * @return {@link Integer} 默认展示标记
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    Integer getBasicBarVisible();

    /**
     * 返回基础筛选栏是否不可移除
     *
     * @return {@link Integer} 固定字段标记
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    Integer getBasicBarPinned();

    /**
     * 返回是否必须提供查询条件
     *
     * @return {@link Integer} 必备查询标记
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    Integer getQueryRequired();

    /**
     * 返回基础筛选栏默认宽度档位
     *
     * @return {@link Integer} 默认宽度
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    Integer getBasicBarWidth();

    /**
     * 返回基础筛选栏最大宽度档位
     *
     * @return {@link Integer} 最大宽度
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    Integer getBasicBarMaxWidth();

    /**
     * 返回配置列表展示顺序
     *
     * @return {@link Integer} 展示顺序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    Integer getDisplayOrder();

    /**
     * 返回提交位置
     *
     * @return {@link FilterSubmitTarget} 提交位置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    FilterSubmitTarget getSubmitTarget();
}
