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

package cn.zclabs.panova.infrastructure.persistence.tenant;

import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlChars;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlIdentifiers;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.annotation.AnnotationUtils;

import java.util.*;

/**
 * 启动后汇总不追加统一租户条件的表，声明来自 {@link TenantIgnoreTable} 和 {@link TenantIgnoreTableProvider}
 * 单例初始化前每次收集，之后固定清单；cte_ 前缀视为 CTE 别名跳过，内部物理表仍独立判断
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Slf4j
public class TenantIgnoreTableRegistry implements SmartInitializingSingleton {

    /**
     * 递归 CTE 别名统一前缀；Mapper XML 编写 {@code WITH RECURSIVE} 时应以此前缀命名
     */
    public static final String CTE_ALIAS_PREFIX = "cte_";

    /**
     * 没有 DO 的表的声明方
     */
    private final Collection<TenantIgnoreTableProvider> providers;

    /**
     * 已固定的物理表名，统一为不带 schema 的小写名称；单例创建完成前为 null
     */
    private volatile Set<String> tableNames;

    /**
     * 创建注册表，实际收集在单例初始化完成后执行
     *
     * @param providers 没有 DO 的表的声明方，可为空集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public TenantIgnoreTableRegistry(Collection<TenantIgnoreTableProvider> providers) {
        this.providers = List.copyOf(providers);
    }

    /**
     * 全部单例创建后收集清单
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Override
    public void afterSingletonsInstantiated() {
        Set<String> names = collect();
        tableNames = names;
        log.info("租户忽略表收集完成, tableCount={}, tables={}", names.size(), new TreeSet<>(names));
    }

    /**
     * 判断表名是否不追加统一租户条件
     *
     * @param tableName 物理表名，可带 schema 或引号，或 {@code WITH RECURSIVE} 定义的 CTE 别名
     * @return {@code boolean} true 表示不追加租户条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public boolean isIgnored(String tableName) {
        if (StringUtils.isBlank(tableName)) {
            return false;
        }
        String normalized = normalize(tableName);
        // CTE 别名按命名前缀识别，避免与物理表清单混合维护
        return normalized.startsWith(CTE_ALIAS_PREFIX) || tableNames().contains(normalized);
    }

    /**
     * 返回已收集的物理表名
     *
     * @return {@link Set} 不可修改的小写表名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public Set<String> tableNames() {
        Set<String> names = tableNames;
        return Objects.requireNonNullElseGet(names, this::collect);
    }

    /**
     * 汇总 DO 注解与声明方提供的表名
     *
     * @return {@link Set} 不可修改的小写表名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private Set<String> collect() {
        // 1. 读取已解析 DO 上的注解
        Set<String> names = new TreeSet<>();
        for (TableInfo tableInfo : TableInfoHelper.getTableInfos()) {
            if (AnnotationUtils.findAnnotation(tableInfo.getEntityType(), TenantIgnoreTable.class) != null) {
                names.add(normalize(tableInfo.getTableName()));
            }
        }
        // 2. 合并没有 DO 的表
        for (TenantIgnoreTableProvider provider : providers) {
            for (String name : provider.tableNames()) {
                if (StringUtils.isBlank(name)) {
                    throw new IllegalStateException("租户忽略表名不能为空：%s".formatted(provider.getClass().getName()));
                }
                names.add(normalize(name));
            }
        }
        return Set.copyOf(names);
    }

    /**
     * 去掉 schema 和引号并转小写，与 SQL 解析得到的表名统一比较
     *
     * @param tableName 原始表名
     * @return {@link String} 规范化后的表名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private static String normalize(String tableName) {
        String name = tableName.trim();
        name = name.substring(name.lastIndexOf(SqlChars.QUALIFIER_SEPARATOR) + 1);
        return SqlIdentifiers.unquote(name).toLowerCase(Locale.ROOT);
    }
}
