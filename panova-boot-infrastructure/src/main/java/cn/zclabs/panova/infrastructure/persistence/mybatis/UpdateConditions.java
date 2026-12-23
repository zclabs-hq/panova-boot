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

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.entity.HasUpdated;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;

import java.time.Instant;
import java.util.Collection;

/**
 * 包装同一个 {@link LambdaUpdateWrapper} 追加条件和赋值，不自动忽略空值或空集合
 * 条件完整性由仓储调用方保证，本组件不执行更新、权限检查或参数校验
 *
 * @param <T> 数据对象类型
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class UpdateConditions<T> {

    /**
     * jsonb 列的参数映射：条件构造器赋值不读取字段上的 typeHandler，需要在参数上显式指定
     */
    private static final String JSONB_MAPPING = "jdbcType=OTHER,typeHandler=%s"
        .formatted(JsonbStringTypeHandler.class.getName());

    /**
     * 当前更新语句的条件与字段赋值
     */
    private final LambdaUpdateWrapper<T> wrapper;

    /**
     * 创建新的链式更新构造器
     *
     * @param entityClass 数据对象类型
     * @param <T>         数据对象类型
     * @return {@link UpdateConditions} 链式更新构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static <T> UpdateConditions<T> lambda(Class<T> entityClass) {
        return new UpdateConditions<>(Wrappers.lambdaUpdate(entityClass));
    }

    /**
     * 追加 eq 条件
     *
     * @param column 列 Lambda 引用
     * @param value  匹配值
     * @return {@link UpdateConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public UpdateConditions<T> eq(SFunction<T, ?> column, Object value) {
        wrapper.eq(column, value);
        return this;
    }

    /**
     * 追加 ne 条件
     *
     * @param column 列 Lambda 引用
     * @param value  排除值
     * @return {@link UpdateConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public UpdateConditions<T> ne(SFunction<T, ?> column, Object value) {
        wrapper.ne(column, value);
        return this;
    }

    /**
     * 追加 in 条件
     *
     * @param column 列 Lambda 引用
     * @param values 匹配值集合
     * @return {@link UpdateConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public UpdateConditions<T> in(SFunction<T, ?> column, Collection<?> values) {
        wrapper.in(column, values);
        return this;
    }

    /**
     * 追加 lt 条件
     *
     * @param column 列 Lambda 引用
     * @param value  上界值
     * @return {@link UpdateConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public UpdateConditions<T> lt(SFunction<T, ?> column, Object value) {
        wrapper.lt(column, value);
        return this;
    }

    /**
     * 追加 le 条件
     *
     * @param column 列 Lambda 引用
     * @param value  包含边界的上界值
     * @return {@link UpdateConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public UpdateConditions<T> le(SFunction<T, ?> column, Object value) {
        wrapper.le(column, value);
        return this;
    }

    /**
     * 追加 is not null 条件
     *
     * @param column 列 Lambda 引用
     * @return {@link UpdateConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public UpdateConditions<T> isNotNull(SFunction<T, ?> column) {
        wrapper.isNotNull(column);
        return this;
    }

    /**
     * 限定当前工作区的行：租户工作区按租户 ID 匹配，平台后台显式限定 {@code tenant_id IS NULL}；
     * 平台身份下租户拦截器不追加条件，自己写租户列的查询都要加上这一条
     *
     * @param tenantColumn 租户列 Lambda 引用
     * @param tenantId     当前租户 ID，平台后台为空
     * @return {@link UpdateConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public UpdateConditions<T> workspace(SFunction<T, ?> tenantColumn, Long tenantId) {
        return tenantId == null ? isNull(tenantColumn) : eq(tenantColumn, tenantId);
    }

    /**
     * 追加 is null 条件
     *
     * @param column 列 Lambda 引用
     * @return {@link UpdateConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public UpdateConditions<T> isNull(SFunction<T, ?> column) {
        wrapper.isNull(column);
        return this;
    }

    /**
     * 追加 SET 赋值
     *
     * @param column 列 Lambda 引用
     * @param value  写入值
     * @return {@link UpdateConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public UpdateConditions<T> set(SFunction<T, ?> column, Object value) {
        wrapper.set(column, value);
        return this;
    }

    /**
     * 追加 jsonb 列的 SET 赋值；不指定 typeHandler 时参数按文本绑定，PostgreSQL 会拒绝写入 jsonb 列
     *
     * @param column 列 Lambda 引用，对应 jsonb 列
     * @param json   JSON 文本，为空时写入 SQL NULL
     * @return {@link UpdateConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public UpdateConditions<T> setJsonb(SFunction<T, ?> column, String json) {
        wrapper.set(column, json, JSONB_MAPPING);
        return this;
    }

    /**
     * 把列写成 SQL NULL
     *
     * @param column 列 Lambda 引用
     * @return {@link UpdateConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public UpdateConditions<T> setNull(SFunction<T, ?> column) {
        wrapper.set(column, null);
        return this;
    }

    /**
     * 原样追加受信任的 SET SQL 片段，不转义标识符或为片段中的外部输入自动绑定参数
     *
     * @param sql SET 片段，例如 {@code version = version + 1}
     * @return {@link UpdateConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public UpdateConditions<T> setSql(String sql) {
        wrapper.setSql(sql);
        return this;
    }

    /**
     * 追加受信任的 SET SQL 片段，片段中的 {@code {0}}、{@code {1}} 等占位符按顺序绑定为预编译参数
     *
     * @param sql    SET 片段，例如 {@code read_at = COALESCE(read_at, {0})}
     * @param params 按占位符顺序绑定的参数值
     * @return {@link UpdateConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public UpdateConditions<T> setSql(String sql, Object... params) {
        wrapper.setSql(sql, params);
        return this;
    }

    /**
     * 追加更新审计字段（{@code updated_at}、{@code updated_by}、{@code updated_by_name}），
     * 供 {@code mapper.update(null, wrapper)} 条件更新在不传空 DO 实例的前提下同步写入修改人与修改时间
     *
     * @return {@link UpdateConditions} 自身
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public UpdateConditions<T> setUpdateAudit() {
        Class<T> entityClass = wrapper.getEntityClass();
        if (entityClass == null || !HasUpdated.class.isAssignableFrom(entityClass)) {
            throw new IllegalStateException("实体未实现 HasUpdated，无法追加更新审计字段");
        }
        UserContext user = UserContextHolder.get();
        wrapper.setSql("updated_at = {0}, updated_by = {1,jdbcType=BIGINT}, updated_by_name = {2,jdbcType=VARCHAR}",
            Instant.now(), user.userId(), user.realName());
        return this;
    }

    /**
     * 返回当前持有的可变条件构造器，不复制或冻结已构造的条件
     *
     * @return {@link LambdaUpdateWrapper} 原生更新条件构造器，兼容 {@code update(null, wrapper)}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public LambdaUpdateWrapper<T> build() {
        return wrapper;
    }
}
