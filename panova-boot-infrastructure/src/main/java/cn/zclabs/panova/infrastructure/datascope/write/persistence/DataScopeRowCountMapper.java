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

package cn.zclabs.panova.infrastructure.datascope.write.persistence;

import org.apache.ibatis.annotations.Flush;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.executor.BatchResult;

import java.util.List;

/**
 * 写入复查使用的通用计数 SQL，查询经过租户和数据范围拦截器，不附加逻辑删除条件
 * 表名和主键列须来自已校验的资源元数据，主键数组作为 JDBC ARRAY 绑定
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Mapper
public interface DataScopeRowCountMapper {

    /**
     * 以一个主键数组参数统计当前上下文中可查询的记录数
     *
     * @param table     已校验的资源表名
     * @param keyColumn 已校验的主键列
     * @param ids       本批主键数组，不作为 SQL 文本拼接
     * @return {@code long} 经租户和数据范围条件过滤后的命中记录数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    long countByIds(@Param("table") String table, @Param("keyColumn") String keyColumn, @Param("ids") Long[] ids);

    /**
     * 执行当前会话中缓存的批量语句，使写入结果和回填主键在提交前复查时可用
     *
     * @return {@link List} 批量执行结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Flush
    List<BatchResult> flushStatements();
}
