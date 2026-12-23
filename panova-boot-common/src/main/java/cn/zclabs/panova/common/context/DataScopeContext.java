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

package cn.zclabs.panova.common.context;

/**
 * 请求的数据范围模式，{@code SCOPED} 按用户授权过滤，{@code UNSCOPED} 表示明确豁免
 * 未建立上下文不能视为豁免
 *
 * @param mode 数据范围模式
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
public record DataScopeContext(DataScopeMode mode) {

    /**
     * 请求级数据范围模式
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public enum DataScopeMode {

        /**
         * 系统任务或显式豁免，不注入行级条件
         */
        UNSCOPED,

        /**
         * 按当前登录用户的角色规则注入行级条件
         */
        SCOPED,

        /**
         * 查询待操作记录时使用 WRITE 范围，不扩大当前用户的权限
         */
        SCOPED_WRITE
    }

    /**
     * 创建明确不参与数据权限的上下文
     *
     * @return {@link DataScopeContext} 未参与上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static DataScopeContext unscoped() {
        return new DataScopeContext(DataScopeMode.UNSCOPED);
    }

    /**
     * 创建按当前登录用户计算的上下文
     *
     * @return {@link DataScopeContext} 已参与上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static DataScopeContext scoped() {
        return new DataScopeContext(DataScopeMode.SCOPED);
    }

    /**
     * 创建按 WRITE 规则查询待操作记录的上下文
     *
     * @return {@link DataScopeContext} 写入范围上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static DataScopeContext scopedWrite() {
        return new DataScopeContext(DataScopeMode.SCOPED_WRITE);
    }

    /**
     * 判断查询是否需要使用 WRITE 规则
     *
     * @return {@code boolean} 是否检查写入范围
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean isWriteScoped() {
        return mode == DataScopeMode.SCOPED_WRITE;
    }

    /**
     * 判断入口是否已确认不参与
     *
     * @return {@code boolean} 未参与时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean isUnscoped() {
        return mode == DataScopeMode.UNSCOPED;
    }

    /**
     * 判断入口是否声明要追加行范围
     *
     * @return {@code boolean} 已参与时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean isScoped() {
        return mode == DataScopeMode.SCOPED || isWriteScoped();
    }

    /**
     * 模式必须明确，空模式不能进入 SQL 改写
     *
     * @return {@code boolean} 模式非空时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean isComplete() {
        return mode != null;
    }
}
