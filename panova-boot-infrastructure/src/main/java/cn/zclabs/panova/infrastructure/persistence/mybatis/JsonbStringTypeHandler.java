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

import java.sql.*;

/**
 * 将 JSON 文本以 JDBC OTHER 绑定，供 PostgreSQL jsonb 字段使用
 * <p>
 * 只用于明确声明的 JSONB 字段，不注册为全局 String 处理器
 * 本组件不解析或校验 JSON，输入格式及目标列是否兼容由驱动和数据库检查
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-18
 */
public class JsonbStringTypeHandler extends BaseTypeHandler<String> {

    /**
     * 以 JDBC OTHER 写入非空文本，不创建独立的 jsonb 类型对象或预先解析 JSON
     *
     * @param preparedStatement 预编译语句
     * @param index             参数位置
     * @param parameter         JSON 文本
     * @param jdbcType          JDBC 类型，可为空
     * @throws SQLException 写入失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public void setNonNullParameter(PreparedStatement preparedStatement, int index, String parameter, JdbcType jdbcType) throws SQLException {
        preparedStatement.setObject(index, parameter, Types.OTHER);
    }

    /**
     * 读取指定列名的 JSONB 文本
     *
     * @param resultSet  结果集
     * @param columnName 列名
     * @return {@link String} JSON 文本，空值时返回 {@code null}
     * @throws SQLException 读取失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public String getNullableResult(ResultSet resultSet, String columnName) throws SQLException {
        return resultSet.getString(columnName);
    }

    /**
     * 读取指定列序号的 JSONB 文本
     *
     * @param resultSet   结果集
     * @param columnIndex 列序号
     * @return {@link String} JSON 文本，空值时返回 {@code null}
     * @throws SQLException 读取失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public String getNullableResult(ResultSet resultSet, int columnIndex) throws SQLException {
        return resultSet.getString(columnIndex);
    }

    /**
     * 读取存储过程输出参数中的 JSONB 文本
     *
     * @param callableStatement 存储过程语句
     * @param columnIndex       参数序号
     * @return {@link String} JSON 文本，空值时返回 {@code null}
     * @throws SQLException 读取失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public String getNullableResult(CallableStatement callableStatement, int columnIndex) throws SQLException {
        return callableStatement.getString(columnIndex);
    }
}
