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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlLikeUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

/**
 * Repository 固定字段查询条件工具，普通条件跳过空值和空白字符串，Always 始终追加，If 根据 apply 决定是否追加
 * 同一实例的链式调用修改同一个条件构造器，build 不创建副本；模糊查询转义输入中的通配符
 *
 * @param <T> 数据对象类型
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class QueryConditions<T> {

    /**
     * 当前查询正在累积的筛选和排序条件
     */
    private final LambdaQueryWrapper<T> wrapper;

    /**
     * 创建新的链式条件构造器
     *
     * @param entityClass 数据对象类型
     * @param <T>         数据对象类型
     * @return {@link QueryConditions} 链式条件构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static <T> QueryConditions<T> lambda(Class<T> entityClass) {
        return new QueryConditions<>(Wrappers.lambdaQuery(entityClass));
    }

    /**
     * 包装调用方已有的条件构造器，后续链式调用会修改同一实例，不复制原条件
     *
     * @param wrapper 已有的 {@link LambdaQueryWrapper} 实例
     * @param <T>     数据对象类型
     * @return {@link QueryConditions} 链式条件构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static <T> QueryConditions<T> of(LambdaQueryWrapper<T> wrapper) {
        return new QueryConditions<>(wrapper);
    }

    /**
     * 判断值是否"存在"：非 null、非空字符串、非空白字符串、非空集合、非空数组
     *
     * @param value 待判断值
     * @return {@code boolean} true 表示应拼接本次条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    private static boolean isPresent(Object value) {
        if (value instanceof String s) {
            return StringUtils.isNotBlank(s);
        }
        return ObjectUtils.isNotEmpty(value);
    }

    /**
     * 值非空时追加 eq 条件
     *
     * @param column 列 Lambda 引用
     * @param value  查询值
     * @return {@link QueryConditions} 自身，便于链式调用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> eq(SFunction<T, ?> column, Object value) {
        return eqIf(column, value, isPresent(value));
    }

    /**
     * 值非空时追加 ne 条件
     *
     * @param column 列 Lambda 引用
     * @param value  查询值
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> ne(SFunction<T, ?> column, Object value) {
        return neIf(column, value, isPresent(value));
    }

    /**
     * 字符串非空时追加 like 条件，值为用户原文，通配符由 {@link SqlLikeUtils} 转义
     *
     * @param column 列 Lambda 引用
     * @param value  字符串查询值
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> like(SFunction<T, ?> column, String value) {
        return likeIf(column, value, StringUtils.isNotBlank(value));
    }

    /**
     * 字符串非空时追加右模糊 like 条件（右侧加 %），值为用户原文，通配符由 {@link SqlLikeUtils} 转义
     *
     * @param column 列 Lambda 引用
     * @param value  字符串查询值
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> likeRight(SFunction<T, ?> column, String value) {
        return likeRightIf(column, value, StringUtils.isNotBlank(value));
    }

    /**
     * 字符串非空时追加左模糊 like 条件（左侧加 %），值为用户原文，通配符由 {@link SqlLikeUtils} 转义
     *
     * @param column 列 Lambda 引用
     * @param value  字符串查询值
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> likeLeft(SFunction<T, ?> column, String value) {
        return likeLeftIf(column, value, StringUtils.isNotBlank(value));
    }

    /**
     * 集合非空时追加 in 条件
     *
     * @param column 列 Lambda 引用
     * @param values 查询值集合
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> in(SFunction<T, ?> column, Collection<?> values) {
        return inIf(column, values, ObjectUtils.isNotEmpty(values));
    }

    /**
     * 下界值非空时追加 ge 条件（大于等于）
     *
     * @param column 列 Lambda 引用
     * @param value  下界值
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> ge(SFunction<T, ?> column, Object value) {
        return geIf(column, value, isPresent(value));
    }

    /**
     * 上界值非空时追加 le 条件（小于等于）
     *
     * @param column 列 Lambda 引用
     * @param value  上界值
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> le(SFunction<T, ?> column, Object value) {
        return leIf(column, value, isPresent(value));
    }

    /**
     * 下界值非空时追加 gt 条件（大于）
     *
     * @param column 列 Lambda 引用
     * @param value  下界值
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> gt(SFunction<T, ?> column, Object value) {
        if (isPresent(value)) {
            wrapper.gt(column, value);
        }
        return this;
    }

    /**
     * 上界值非空时追加 lt 条件（小于）
     *
     * @param column 列 Lambda 引用
     * @param value  上界值
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> lt(SFunction<T, ?> column, Object value) {
        if (isPresent(value)) {
            wrapper.lt(column, value);
        }
        return this;
    }

    /**
     * 区间任一端非空时追加 between/ge/le 条件；两端均为空时跳过
     *
     * @param column 列 Lambda 引用
     * @param start  区间下界，允许为 null
     * @param end    区间上界，允许为 null
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> between(SFunction<T, ?> column, Object start, Object end) {
        boolean hasStart = isPresent(start);
        boolean hasEnd = isPresent(end);
        if (hasStart && hasEnd) {
            wrapper.between(column, start, end);
        } else if (hasStart) {
            wrapper.ge(column, start);
        } else if (hasEnd) {
            wrapper.le(column, end);
        }
        return this;
    }

    /**
     * 无条件追加等值条件，null 不自动改写为 IS NULL
     *
     * @param column 列 Lambda 引用
     * @param value  查询值
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> eqAlways(SFunction<T, ?> column, Object value) {
        wrapper.eq(column, value);
        return this;
    }

    /**
     * 无条件追加 ne 条件
     *
     * @param column 列 Lambda 引用
     * @param value  查询值
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> neAlways(SFunction<T, ?> column, Object value) {
        wrapper.ne(column, value);
        return this;
    }

    /**
     * 无条件追加 like 条件，值为用户原文，通配符由 {@link SqlLikeUtils} 转义
     *
     * @param column 列 Lambda 引用
     * @param value  字符串查询值
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> likeAlways(SFunction<T, ?> column, String value) {
        wrapper.like(column, SqlLikeUtils.escape(value));
        return this;
    }

    /**
     * 无条件追加 in 条件
     *
     * @param column 列 Lambda 引用
     * @param values 查询值集合
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> inAlways(SFunction<T, ?> column, Collection<?> values) {
        wrapper.in(column, values);
        return this;
    }

    /**
     * 按主键和逗号分隔的祖先路径限定子树，包含根节点及其下级
     * 根节点 ID 须先规范化且非空，主键与祖先匹配条件放在同一 OR 分组内
     *
     * @param idColumn        节点主键列
     * @param ancestorsColumn 祖先路径列
     * @param rootIds         已规范化的根节点 ID
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> subtree(SFunction<T, Long> idColumn, SFunction<T, String> ancestorsColumn, Collection<Long> rootIds) {
        return and(nested -> {
            nested.inAlways(idColumn, rootIds);
            for (Long rootId : rootIds) {
                String token = Long.toString(rootId);
                nested.or().eqAlways(ancestorsColumn, token)
                    .or().likeRightIf(ancestorsColumn, token + Chars.COMMA, true)
                    .or().likeIf(ancestorsColumn, Chars.COMMA + token + Chars.COMMA, true)
                    .or().likeLeftIf(ancestorsColumn, Chars.COMMA + token, true);
            }
        });
    }

    /**
     * 限定当前工作区的行：租户工作区按租户 ID 匹配，平台后台显式限定 {@code tenant_id IS NULL}；
     * 平台身份下租户拦截器不追加条件，自己写租户列的查询都要加上这一条
     *
     * @param tenantColumn 租户列 Lambda 引用
     * @param tenantId     当前租户 ID，平台后台为空
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> workspace(SFunction<T, ?> tenantColumn, Long tenantId) {
        return tenantId == null ? isNull(tenantColumn) : eqAlways(tenantColumn, tenantId);
    }

    /**
     * 追加 is null 条件
     *
     * @param column 列 Lambda 引用
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> isNull(SFunction<T, ?> column) {
        wrapper.isNull(column);
        return this;
    }

    /**
     * 追加 is not null 条件
     *
     * @param column 列 Lambda 引用
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> isNotNull(SFunction<T, ?> column) {
        wrapper.isNotNull(column);
        return this;
    }

    /**
     * 追加嵌套 AND 分组，分组内继续用 {@link QueryConditions}，不要退回 {@code Wrappers}
     *
     * @param nested 分组内的条件
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> and(Consumer<QueryConditions<T>> nested) {
        wrapper.and(inner -> nested.accept(QueryConditions.of(inner)));
        return this;
    }

    /**
     * 追加嵌套 OR 分组，分组内继续用 {@link QueryConditions}
     *
     * @param nested 分组内的条件
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> or(Consumer<QueryConditions<T>> nested) {
        wrapper.or(inner -> nested.accept(QueryConditions.of(inner)));
        return this;
    }

    /**
     * 为下一段条件设置 OR 连接，连续追加多个 OR 条件时须分别调用或使用嵌套分组
     *
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> or() {
        wrapper.or();
        return this;
    }

    /**
     * 只查询指定列，避免为取主键或少量字段而加载整行
     *
     * @param columns 列 Lambda 引用
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    @SafeVarargs
    public final QueryConditions<T> select(SFunction<T, ?>... columns) {
        if (ObjectUtils.isNotEmpty(columns)) {
            wrapper.select(columns);
        }
        return this;
    }

    /**
     * 按调用方的判断追加等值条件，不检查值是否为空
     *
     * @param column 列 Lambda 引用
     * @param value  查询值
     * @param apply  是否应用
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> eqIf(SFunction<T, ?> column, Object value, boolean apply) {
        if (apply) {
            wrapper.eq(column, value);
        }
        return this;
    }

    /**
     * 按调用方的判断追加不等条件，不检查值是否为空
     *
     * @param column 列 Lambda 引用
     * @param value  查询值
     * @param apply  是否应用
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> neIf(SFunction<T, ?> column, Object value, boolean apply) {
        if (apply) {
            wrapper.ne(column, value);
        }
        return this;
    }

    /**
     * 按调用方的判断追加包含匹配，输入中的通配符先由 {@link SqlLikeUtils} 转义
     *
     * @param column 列 Lambda 引用
     * @param value  字符串查询值
     * @param apply  是否应用
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> likeIf(SFunction<T, ?> column, String value, boolean apply) {
        if (apply) {
            wrapper.like(column, SqlLikeUtils.escape(value));
        }
        return this;
    }

    /**
     * 按调用方的判断追加前缀匹配，输入中的通配符先转义
     *
     * @param column 列 Lambda 引用
     * @param value  字符串查询值
     * @param apply  是否应用
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> likeRightIf(SFunction<T, ?> column, String value, boolean apply) {
        if (apply) {
            wrapper.likeRight(column, SqlLikeUtils.escape(value));
        }
        return this;
    }

    /**
     * 按调用方的判断追加后缀匹配，输入中的通配符先转义
     *
     * @param column 列 Lambda 引用
     * @param value  字符串查询值
     * @param apply  是否应用
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> likeLeftIf(SFunction<T, ?> column, String value, boolean apply) {
        if (apply) {
            wrapper.likeLeft(column, SqlLikeUtils.escape(value));
        }
        return this;
    }

    /**
     * 按调用方的判断追加 IN 条件，不检查集合是否为空
     *
     * @param column 列 Lambda 引用
     * @param values 查询值集合
     * @param apply  是否应用
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> inIf(SFunction<T, ?> column, Collection<?> values, boolean apply) {
        if (apply) {
            wrapper.in(column, values);
        }
        return this;
    }

    /**
     * 按调用方的判断追加大于等于条件，不检查值是否为空
     *
     * @param column 列 Lambda 引用
     * @param value  下界值
     * @param apply  是否应用
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> geIf(SFunction<T, ?> column, Object value, boolean apply) {
        if (apply) {
            wrapper.ge(column, value);
        }
        return this;
    }

    /**
     * 按调用方的判断追加小于等于条件，不检查值是否为空
     *
     * @param column 列 Lambda 引用
     * @param value  上界值
     * @param apply  是否应用
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public QueryConditions<T> leIf(SFunction<T, ?> column, Object value, boolean apply) {
        if (apply) {
            wrapper.le(column, value);
        }
        return this;
    }

    /**
     * 追加升序排序
     *
     * @param columns 列 Lambda 引用
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    @SafeVarargs
    public final QueryConditions<T> orderByAsc(SFunction<T, ?>... columns) {
        if (ObjectUtils.isNotEmpty(columns)) {
            wrapper.orderByAsc(List.of(columns));
        }
        return this;
    }

    /**
     * 追加降序排序
     *
     * @param columns 列 Lambda 引用
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    @SafeVarargs
    public final QueryConditions<T> orderByDesc(SFunction<T, ?>... columns) {
        if (ObjectUtils.isNotEmpty(columns)) {
            wrapper.orderByDesc(List.of(columns));
        }
        return this;
    }

    /**
     * 追加分组
     *
     * @param columns 列 Lambda 引用
     * @return {@link QueryConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    @SafeVarargs
    public final QueryConditions<T> groupBy(SFunction<T, ?>... columns) {
        if (ObjectUtils.isNotEmpty(columns)) {
            wrapper.groupBy(List.of(columns));
        }
        return this;
    }

    /**
     * 返回当前持有的可变条件构造器，后续链式调用仍会修改此实例
     *
     * @return {@link LambdaQueryWrapper} 原生查询条件构造器，兼容 {@code selectPage / selectList / selectCount} 等调用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public LambdaQueryWrapper<T> build() {
        return wrapper;
    }
}
