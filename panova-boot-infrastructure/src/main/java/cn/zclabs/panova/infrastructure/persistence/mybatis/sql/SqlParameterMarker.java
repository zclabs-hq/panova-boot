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

package cn.zclabs.panova.infrastructure.persistence.mybatis.sql;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.regex.Pattern;

/**
 * 数据范围编译阶段使用的参数位置标记
 * <p>
 * 标记序号用于定位参数值，拦截器按标记在最终 SQL 中的位置放入 JDBC 参数映射
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SqlParameterMarker {

    /**
     * 约定保留的内部参数标记前缀，本身符合标识符语法，业务 SQL 应避免与之冲突
     */
    public static final String PREFIX = "__panova_condition_";

    /**
     * 内部参数标记后缀，用来限定序号边界
     */
    public static final String SUFFIX = "__";

    /**
     * 匹配参数标记并在第一组捕获参数序号，编译器重编号和拦截器绑定共用
     */
    public static final Pattern PATTERN = Pattern.compile(Pattern.quote(PREFIX) + "(\\d+)" + Pattern.quote(SUFFIX));

    /**
     * 生成指定序号的内部占位标记
     *
     * @param index 从 0 开始的非负参数序号，由调用方保证，不在本方法校验范围
     * @return {@link String} 占位标记
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static String at(int index) {
        return PREFIX + index + SUFFIX;
    }

    /**
     * 将 SQL 中全部参数标记的序号整体增加指定偏移，合并多段条件时避免编号重复
     *
     * @param sql    条件 SQL
     * @param offset 前面已经占用的参数数量
     * @return {@link String} 重编号后的 SQL
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static String rebase(String sql, int offset) {
        if (offset == 0 || !sql.contains(PREFIX)) {
            return sql;
        }
        // 单次扫描替换全部标记，耗时与 SQL 长度成线性关系
        return PATTERN.matcher(sql).replaceAll(match -> at(offset + Integer.parseInt(match.group(1))));
    }
}
