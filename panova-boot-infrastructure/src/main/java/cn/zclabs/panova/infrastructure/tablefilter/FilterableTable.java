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

package cn.zclabs.panova.infrastructure.tablefilter;

import cn.zclabs.panova.common.enums.WorkspaceType;

import java.lang.annotation.*;

/**
 * 声明一个服务端表格页面入口
 * <p>
 * {@code tableKey} 标识字段配置，具体 SQL 在执行时校验字段能力
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Repeatable(FilterableTable.Bindings.class)
public @interface FilterableTable {

    /**
     * 表格标识，前后端和配置表共用
     *
     * @return {@link String} 表格标识
     */
    String tableKey();

    /**
     * 声明分页入口所属工作区，扫描器只接受 {@code PLATFORM} 或 {@code TENANT}
     *
     * @return {@link WorkspaceType} 工作区
     */
    WorkspaceType workspace();

    /**
     * 是否开放动态排序；关闭时由 Mapper 保持固定顺序
     *
     * @return {@code boolean} 默认开放
     */
    boolean sorting() default true;

    /**
     * 同一入口服务多个表格时的声明集合
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    @interface Bindings {
        /**
         * 返回同一方法上的全部表格声明
         *
         * @return {@code FilterableTable[]} 表格声明数组
         */
        FilterableTable[] value();
    }

}
