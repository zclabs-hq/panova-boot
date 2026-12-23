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

package cn.zclabs.panova.infrastructure.persistence.changetracking;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.core.metadata.TableFieldInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Component;

import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 延迟扫描 {@link ChangeTracked} 实体，通过已登记的 MyBatis 元数据收集追踪表和普通字段的忽略、遮罩声明
 * {@link TableInfoHelper} 必须已有实体映射，目录只装载一次，不扫描主键字段的忽略或遮罩注解
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
@Component
public class ChangeTrackingTableCatalog {

    /**
     * 业务模块根包，与启动校验、拦截器共用同一扫描范围
     *
     * @since 1.0.0 - 2026-05-04
     */
    public static final String DEFAULT_SCAN_PACKAGE = "cn.zclabs.panova.modules";

    /**
     * 需要审计的表尚未装配 Mapper 时使用的启动错误模板
     */
    private static final String TABLE_INFO_MISSING = "%s 尚未注册 MyBatis-Plus 表信息，请确认对应 Mapper 已加载";

    /**
     * 查找变更审计数据对象的包范围
     */
    private final List<String> scanPackages;

    /**
     * 已加载的变更审计表目录，整体替换以保持读取一致
     */
    private final AtomicReference<LoadedCatalog> catalog = new AtomicReference<>();

    /**
     * 扫描业务模块和插件中的追踪实体
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    public ChangeTrackingTableCatalog() {
        this(List.of(DEFAULT_SCAN_PACKAGE, "cn.zclabs.panova.plugins"));
    }

    /**
     * 指定扫描包，供单测注入夹具包
     *
     * @param scanPackages 扫描根包
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    ChangeTrackingTableCatalog(List<String> scanPackages) {
        this.scanPackages = List.copyOf(scanPackages);
    }

    /**
     * 已追踪表名，大小写与 {@link TableInfo#getTableName()} 一致
     *
     * @return {@link Set} 表名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    public Set<String> trackedTables() {
        return catalog().names();
    }

    /**
     * 全部追踪表声明
     *
     * @return {@link Collection} 表声明
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    public Collection<TrackedTable> all() {
        return catalog().tables().values();
    }

    /**
     * 从已初始化的实体映射读取表名和普通字段注解，不检查触发器是否实际安装
     *
     * @param entityClass 实体类
     * @return {@link Optional} 未标注 {@link ChangeTracked} 时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    public Optional<TrackedTable> inspect(Class<?> entityClass) {
        // 1. 无注解则不追踪
        if (entityClass == null || entityClass.getAnnotation(ChangeTracked.class) == null) {
            return Optional.empty();
        }

        // 2. 必须已有 MyBatis-Plus 表信息
        TableInfo tableInfo = TableInfoHelper.getTableInfo(entityClass);
        if (tableInfo == null) {
            throw new IllegalStateException(TABLE_INFO_MISSING.formatted(entityClass.getName()));
        }

        // 3. 从参与数据库映射的字段中收集忽略列和遮罩列
        Set<String> ignoredColumns = new TreeSet<>();
        Set<String> maskedColumns = new TreeSet<>();
        for (TableFieldInfo fieldInfo : tableInfo.getFieldList()) {
            if (!persistent(fieldInfo)) {
                continue;
            }
            Field field = fieldInfo.getField();
            if (field == null) {
                continue;
            }
            if (field.getAnnotation(ChangeIgnored.class) != null) {
                ignoredColumns.add(fieldInfo.getColumn());
            }
            if (field.getAnnotation(ChangeMasked.class) != null) {
                maskedColumns.add(fieldInfo.getColumn());
            }
        }
        return Optional.of(new TrackedTable(
            tableInfo.getTableName(),
            Set.copyOf(ignoredColumns),
            Set.copyOf(maskedColumns)));
    }

    /**
     * 延迟扫描并缓存表声明与表名集合
     *
     * @return {@link LoadedCatalog} 扫描结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private LoadedCatalog catalog() {
        LoadedCatalog current = catalog.get();
        if (current != null) {
            return current;
        }
        synchronized (this) {
            current = catalog.get();
            if (current != null) {
                return current;
            }
            Map<String, TrackedTable> tables = load();
            current = new LoadedCatalog(tables, Set.copyOf(tables.keySet()));
            catalog.set(current);
            return current;
        }
    }

    /**
     * 扫描声明追踪的实体并装载表信息，同名表后扫描的声明覆盖此前值
     *
     * @return {@link Map} 表名到声明
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private Map<String, TrackedTable> load() {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false);
        // 仅扫描明确声明变更追踪的实体，不按表名猜测是否需要审计
        scanner.addIncludeFilter(new AnnotationTypeFilter(ChangeTracked.class));
        Map<String, TrackedTable> loaded = new LinkedHashMap<>();
        for (String scanPackage : scanPackages) {
            for (BeanDefinition definition : scanner.findCandidateComponents(scanPackage)) {
                String className = definition.getBeanClassName();
                if (className == null) {
                    continue;
                }
                try {
                    Class<?> entityClass = Class.forName(className);
                    inspect(entityClass).ifPresent(table -> loaded.put(table.tableName(), table));
                } catch (ClassNotFoundException ex) {
                    throw new IllegalStateException("无法加载变更追踪实体 %s".formatted(className), ex);
                }
            }
        }
        return Map.copyOf(loaded);
    }

    /**
     * 字段是否参与数据库映射
     *
     * @param fieldInfo 字段
     * @return {@code boolean} 参与数据库映射时为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private static boolean persistent(TableFieldInfo fieldInfo) {
        Field field = fieldInfo.getField();
        if (field == null) {
            return true;
        }
        TableField tableField = field.getAnnotation(TableField.class);
        return tableField == null || tableField.exist();
    }

    /**
     * 扫描完成的表目录
     *
     * @param tables 表名到声明
     * @param names  表名集合，启动后不再重建
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private record LoadedCatalog(Map<String, TrackedTable> tables, Set<String> names) {
    }

    /**
     * 一张追踪表的声明
     *
     * @param tableName      表名
     * @param ignoredColumns 忽略列
     * @param maskedColumns  遮罩列
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    public record TrackedTable(
        String tableName,
        Set<String> ignoredColumns,
        Set<String> maskedColumns) {
    }
}
