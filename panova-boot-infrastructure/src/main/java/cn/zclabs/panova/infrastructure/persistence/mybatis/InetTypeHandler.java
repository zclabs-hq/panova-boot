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
 * 按 PostgreSQL INET 类型绑定 IP 文本，仅用于明确声明该处理器的字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-18
 */
public class InetTypeHandler extends BaseTypeHandler<String> {

    /**
     * 将 IP 文本以 JDBC OTHER 绑定，由数据库目标列解释，不在本处理器校验地址格式
     *
     * @param statement 预编译语句
     * @param index     参数位置，从 1 开始
     * @param parameter 非空 IP 文本
     * @param jdbcType  配置的 JDBC 类型，本方法统一使用 OTHER
     * @throws SQLException JDBC 绑定失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public void setNonNullParameter(PreparedStatement statement, int index, String parameter, JdbcType jdbcType) throws SQLException {
        statement.setObject(index, parameter, Types.OTHER);
    }

    /**
     * 按列名读取数据库返回的 IP 文本，不在此处规范化地址或掩码
     *
     * @param resultSet  结果集
     * @param columnName 列名
     * @return {@link String} 数据库文本，SQL NULL 时为空
     * @throws SQLException JDBC 读取失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public String getNullableResult(ResultSet resultSet, String columnName) throws SQLException {
        return resultSet.getString(columnName);
    }

    /**
     * 按列序号读取数据库返回的 IP 文本
     *
     * @param resultSet   结果集
     * @param columnIndex 列序号，从 1 开始
     * @return {@link String} 数据库文本，SQL NULL 时为空
     * @throws SQLException JDBC 读取失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public String getNullableResult(ResultSet resultSet, int columnIndex) throws SQLException {
        return resultSet.getString(columnIndex);
    }

    /**
     * 从存储过程输出参数读取 IP 文本
     *
     * @param statement   存储过程语句
     * @param columnIndex 参数序号，从 1 开始
     * @return {@link String} 数据库文本，SQL NULL 时为空
     * @throws SQLException JDBC 读取失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public String getNullableResult(CallableStatement statement, int columnIndex) throws SQLException {
        return statement.getString(columnIndex);
    }
}
