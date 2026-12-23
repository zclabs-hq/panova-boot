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
import java.util.Arrays;
import java.util.List;

/**
 * 按 PostgreSQL {@code BIGINT[]} 读写 {@code List<Long>}，仅用于明确声明该处理器的字段
 * 数组为 SQL NULL 时读取为 null，空列表按空数组写入
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-18
 */
public class BigintArrayTypeHandler extends BaseTypeHandler<List<Long>> {

    /**
     * 将非空列表绑定为 BIGINT 数组，忽略映射中配置的 JDBC 类型
     *
     * @throws SQLException JDBC 绑定失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public void setNonNullParameter(PreparedStatement statement, int index, List<Long> parameter, JdbcType jdbcType) throws SQLException {
        Array array = statement.getConnection().createArrayOf("bigint", parameter.toArray());
        try {
            statement.setArray(index, array);
        } finally {
            array.free();
        }
    }

    /**
     * 按列名读取 BIGINT 数组
     *
     * @param resultSet  结果集
     * @param columnName 列名
     * @return {@link List} ID 列表，SQL NULL 时为空
     * @throws SQLException JDBC 读取失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public List<Long> getNullableResult(ResultSet resultSet, String columnName) throws SQLException {
        return toList(resultSet.getArray(columnName));
    }

    /**
     * 按列序号读取 BIGINT 数组
     *
     * @param resultSet   结果集
     * @param columnIndex 列序号，从 1 开始
     * @return {@link List} ID 列表，SQL NULL 时为空
     * @throws SQLException JDBC 读取失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public List<Long> getNullableResult(ResultSet resultSet, int columnIndex) throws SQLException {
        return toList(resultSet.getArray(columnIndex));
    }

    /**
     * 读取存储过程输出的 BIGINT 数组
     *
     * @param statement   可调用语句
     * @param columnIndex 输出参数序号，从 1 开始
     * @return {@link List} ID 列表，SQL NULL 时为空
     * @throws SQLException JDBC 读取失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    @Override
    public List<Long> getNullableResult(CallableStatement statement, int columnIndex) throws SQLException {
        return toList(statement.getArray(columnIndex));
    }

    /**
     * 把 JDBC 数组转成 ID 列表并释放数组资源
     *
     * @param array JDBC 数组，可为空
     * @return {@link List} ID 列表，数组为空时返回 null
     * @throws SQLException JDBC 读取失败时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-18
     */
    private List<Long> toList(Array array) throws SQLException {
        if (array == null) {
            return null;
        }
        try {
            return Arrays.stream((Object[]) array.getArray()).map(item -> ((Number) item).longValue()).toList();
        } finally {
            array.free();
        }
    }
}
