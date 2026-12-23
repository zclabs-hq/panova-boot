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

package cn.zclabs.panova.common.core;

import com.google.common.math.LongMath;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import org.apache.commons.lang3.ObjectUtils;

import java.math.RoundingMode;
import java.util.List;
import java.util.function.Function;

/**
 * 通用分页响应对象（record），统一返回页码、总量与当前页数据
 *
 * <pre>{@code
 * // 方式一：静态工厂
 * RPage.of(1, 20, 100, dataList);
 *
 * // 方式二：Builder，由 Lombok 基于 of 生成，totalPages 自动计算
 * RPage.<UserVO>builder().pageNo(1).pageSize(20).total(100).data(dataList).build();
 * }</pre>
 *
 * @param pageNo     当前页码（从 1 开始）
 * @param pageSize   每页条数
 * @param total      总条数
 * @param totalPages 总页数
 * @param data       当前页数据列表
 * @param <T>        数据泛型
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
public record RPage<T>(@Schema(title = "当前页码", description = "当前结果所在的页码，从 1 开始计数。") long pageNo,
                       @Schema(title = "每页条数", description = "每页最多返回的记录数。") long pageSize,
                       @Schema(title = "总条数", description = "符合查询条件的记录总数。") long total,
                       @Schema(title = "总页数", description = "按当前每页条数计算出的总页数。") long totalPages,
                       @Schema(title = "当前页数据列表", description = "当前分页查询返回的数据列表。") List<T> data) {

    /**
     * 静态工厂：根据页码、每页条数、总条数和数据列表构造分页结果，自动计算总页数
     *
     * @param pageNo   当前页码
     * @param pageSize 每页条数
     * @param total    总条数
     * @param data     当前页数据列表
     * @param <T>      数据泛型
     * @return {@link RPage} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    @Builder
    public static <T> RPage<T> of(long pageNo, long pageSize, long total, List<T> data) {
        return new RPage<>(pageNo, pageSize, total, calcTotalPages(total, pageSize), ObjectUtils.getIfNull(data, List.of()));
    }

    /**
     * 计算总页数
     *
     * @param total    总记录数
     * @param pageSize 每页条数
     * @return {@code long} 总页数；总数 ≤ 0 时返回 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    private static long calcTotalPages(long total, long pageSize) {
        if (total <= 0) {
            return 0;
        }

        // pageSize 不合法时按 1 计算，避免除以 0
        long safePageSize = pageSize <= 0 ? 1 : pageSize;
        return LongMath.divide(total, safePageSize, RoundingMode.CEILING);
    }

    /**
     * 转换当前分页结果中的数据类型
     *
     * @param mapper 数据转换函数
     * @param <U>    目标类型
     * @return {@link RPage} 转换后的分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public <U> RPage<U> map(Function<? super T, ? extends U> mapper) {
        if (ObjectUtils.isEmpty(data)) {
            return new RPage<>(pageNo, pageSize, total, totalPages, List.of());
        }

        List<U> mappedData = data.stream().<U>map(mapper).toList();
        return new RPage<>(pageNo, pageSize, total, totalPages, mappedData);
    }
}
