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
 * 字典领域实体
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@Setter
@SuperBuilder
public class SysDict extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 5689660752736395923L;

    /**
     * 内置字典的起始排序，排在自有字典之后
     */
    private static final int BUILTIN_SORT_START = 10000;

    /**
     * 自有字典的起始排序
     */
    private static final int OWN_SORT_START = 1;

    /**
     * 字典和字典项的排序步长
     */
    public static final int SORT_STEP = 10;

    /**
     * 字典名称
     */
    private String name;

    /**
     * 字典编码，全局唯一
     */
    private String code;

    /**
     * 描述
     */
    private String description;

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
     * 归属租户 ID：{@code null} 表示平台字典，否则为对应租户自建的字典
     */
    private Long tenantId;

    /**
     * 判断是否为系统内置字典
     *
     * @return {@code boolean} true 表示内置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public boolean isBuiltin() {
        return FlagUtils.isTrue(this.builtin);
    }

    /**
     * 根据同类字典当前的最大排序，算出新字典的默认排序
     * <p>
     * 内置字典从 10000 开始，每个加 10；自有字典第一个是 1，之后取大于最大值的下一个 10 的倍数，例如 1 之后是 10，25 之后是 30
     *
     * @param builtin 是否内置字典
     * @param maxSort 同类字典当前最大排序，没有同类字典时为 null
     * @return {@code int} 默认排序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public static int nextSort(boolean builtin, Integer maxSort) {
        if (builtin) {
            return maxSort == null ? BUILTIN_SORT_START : maxSort + SORT_STEP;
        }
        return maxSort == null ? OWN_SORT_START : Math.floorDiv(maxSort, SORT_STEP) * SORT_STEP + SORT_STEP;
    }
}
