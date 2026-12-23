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

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

/**
 * 将 {@link UUID} 交给 PgJDBC 原生对象读写，供日志主键等 UUID 字段使用
 * <p>
 * 由 MyBatis 配置显式注册，本组件不生成 UUID，也不限制或验证其版本为 UUIDv7
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-18
 */
public class UuidTypeHandler extends BaseTypeHandler<UUID> {

    /**
     * 以 JDBC 对象写入，PgJDBC 会按 uuid 绑定
     *
     * @param preparedStatement 预编译语句
     * @param index             参数位置
     * @param parameter         UUID
     * @param jdbcType          JDBC 类型，可为空
     * @throws SQLException 写入失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public void setNonNullParameter(PreparedStatement preparedStatement, int index, UUID parameter, JdbcType jdbcType)
        throws SQLException {
        preparedStatement.setObject(index, parameter);
    }

    /**
     * 按列名读取 UUID
     *
     * @param resultSet  结果集
     * @param columnName 列名
     * @return {@link UUID} 主键；空值时返回 {@code null}
     * @throws SQLException 读取失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public UUID getNullableResult(ResultSet resultSet, String columnName) throws SQLException {
        return resultSet.getObject(columnName, UUID.class);
    }

    /**
     * 按列序号读取 UUID
     *
     * @param resultSet   结果集
     * @param columnIndex 列序号
     * @return {@link UUID} 主键；空值时返回 {@code null}
     * @throws SQLException 读取失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public UUID getNullableResult(ResultSet resultSet, int columnIndex) throws SQLException {
        return resultSet.getObject(columnIndex, UUID.class);
    }

    /**
     * 读取存储过程输出参数中的 UUID
     *
     * @param callableStatement 存储过程语句
     * @param columnIndex       参数序号
     * @return {@link UUID} 主键；空值时返回 {@code null}
     * @throws SQLException 读取失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public UUID getNullableResult(CallableStatement callableStatement, int columnIndex) throws SQLException {
        return callableStatement.getObject(columnIndex, UUID.class);
    }
}
