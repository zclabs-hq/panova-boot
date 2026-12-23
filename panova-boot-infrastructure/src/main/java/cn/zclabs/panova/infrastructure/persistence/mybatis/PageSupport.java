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

package cn.zclabs.panova.infrastructure.persistence.mybatis;

import cn.zclabs.panova.common.core.PageQuery;
import cn.zclabs.panova.common.core.RPage;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Objects;
import java.util.function.Function;

/**
 * MyBatis-Plus 分页工具，集中处理 PageQuery 与 Page 之间的转换
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PageSupport {

    /**
     * 将通用分页查询对象转换为 MyBatis-Plus 分页对象；{@code pageQuery} 为 null 时按 {@code new PageQuery()} 默认分页
     *
     * @param pageQuery 通用分页；为 null 时按 {@code new PageQuery()} 默认分页
     * @param <T>       记录类型
     * @return {@link IPage} MyBatis-Plus 分页对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static <T> IPage<T> toPage(PageQuery pageQuery) {
        PageQuery q = Objects.requireNonNullElseGet(pageQuery, PageQuery::new);
        return new Page<>(q.normalizedPageNo(), q.normalizedPageSize());
    }

    /**
     * 将 MyBatis-Plus 分页结果转换为通用分页响应
     *
     * @param page MyBatis-Plus 分页结果
     * @param <T>  记录类型
     * @return {@link RPage} 通用分页响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static <T> RPage<T> toResult(IPage<T> page) {
        return RPage.of(page.getCurrent(), page.getSize(), page.getTotal(), page.getRecords());
    }

    /**
     * 将 MyBatis-Plus 分页结果转换为通用分页响应，并转换当前页行
     *
     * @param page   MyBatis-Plus 分页结果
     * @param mapper 行转换
     * @param <S>    源记录
     * @param <T>    目标记录
     * @return {@link RPage} 通用分页响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static <S, T> RPage<T> toResult(IPage<S> page, Function<? super S, ? extends T> mapper) {
        return toResult(page).map(mapper);
    }
}
