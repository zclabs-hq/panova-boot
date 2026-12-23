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

package cn.zclabs.panova.infrastructure.tablefilter.registry;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.core.FilterPageQuery;
import cn.zclabs.panova.common.core.PageQuery;
import cn.zclabs.panova.common.filter.FilterOptionType;
import cn.zclabs.panova.common.filter.FilterSubmitTarget;
import cn.zclabs.panova.common.filter.FilterValueKind;
import cn.zclabs.panova.infrastructure.tablefilter.FilterFieldSource;
import cn.zclabs.panova.infrastructure.tablefilter.FilterScalarType;
import cn.zclabs.panova.infrastructure.tablefilter.TableFilterIgnore;
import org.apache.commons.lang3.StringUtils;
import org.springframework.core.annotation.AnnotationUtils;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * 启动时从分页 QueryDTO 生成字段目录，提供配置缺省时的默认值
 * 被忽略字段仍作为普通查询参数提交，不开放自动列筛选和排序
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
public final class FilterFieldCatalog {

    /**
     * 未指定基础筛选布局时占用的默认列数
     */
    private static final int DEFAULT_LAYOUT_SPAN = 2;

    /**
     * 通过反射读取字段说明的 OpenAPI 注解类名，避免强制运行时依赖
     */
    private static final String SCHEMA_ANNOTATION = "io.swagger.v3.oas.annotations.media.Schema";

    /**
     * OpenAPI 注解中的字段标题属性名
     */
    private static final String SCHEMA_TITLE = "title";

    /**
     * OpenAPI 注解中的字段说明属性名
     */
    private static final String SCHEMA_DESCRIPTION = "description";

    private FilterFieldCatalog() {
    }

    /**
     * 收集 QueryDTO 及其业务父类的声明字段，到分页基类或 Object 为止
     * 父类字段放在子类字段之前，此步骤尚未排除静态字段和编译器生成的字段
     *
     * @param queryDtoType 分页查询对象类型
     * @return {@link List} 按类层次和反射返回顺序排列的字段列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public static List<Field> queryRangeFields(Class<?> queryDtoType) {
        List<Field> fields = new ArrayList<>();
        Class<?> type = queryDtoType;
        while (type != null
            && type != FilterPageQuery.class
            && type != PageQuery.class
            && type != Object.class) {
            fields.addAll(0, Arrays.asList(type.getDeclaredFields()));
            type = type.getSuperclass();
        }
        return List.copyOf(fields);
    }

    /**
     * 仅根据 QueryDTO 声明建立字段目录
     *
     * @param queryDtoType 分页查询对象类型
     * @param sorting      表格是否开放动态排序
     * @return {@link List} 字段定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public static List<FilterFieldDefinition> catalog(Class<?> queryDtoType, boolean sorting) {
        return queryRangeFields(queryDtoType).stream()
            .filter(field -> !Modifier.isStatic(field.getModifiers()))
            .filter(field -> !field.isSynthetic())
            .map(field -> toSpec(field, sorting))
            .toList();
    }

    /**
     * 将一个 QueryDTO 属性转成字段定义
     *
     * @param field   QueryDTO 属性
     * @param sorting 表格是否开放动态排序
     * @return {@link FilterFieldDefinition} 字段定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    private static FilterFieldDefinition toSpec(Field field, boolean sorting) {
        String fieldKey = field.getName();
        // 集合字段先取得元素类型；编辑控件类型与实际标量类型分开登记
        boolean collection = Collection.class.isAssignableFrom(field.getType());
        Class<?> scalarClass = collection ? elementType(field) : unwrap(field.getType());
        FilterScalarType scalarType = scalarTypeOf(scalarClass);
        FilterValueKind valueKind = scalarClass.isEnum() ? FilterValueKind.OPTION : scalarType.getDefaultValueKind();
        // 忽略自动列筛选的字段仍作为 QUERY 提交，不能借此取得 SQL 列绑定或排序能力
        boolean filterable = AnnotationUtils.findAnnotation(field, TableFilterIgnore.class) == null;
        FilterSubmitTarget submitTarget = filterable ? FilterSubmitTarget.FILTER : FilterSubmitTarget.QUERY;
        // 未入库时设置页直接使用这些默认值，配置表只覆盖已经保存的配置
        return FilterFieldDefinition.builder()
            .fieldKey(fieldKey)
            .fieldName(fieldNameOf(field))
            .source(filterable ? FilterFieldSource.RESULT_FIELD : FilterFieldSource.FILTER_ONLY)
            .valueKind(valueKind)
            .scalarType(scalarType)
            .operators(scalarType.operators())
            .defaultOperator(scalarType.defaultOperator())
            .optionType(FilterOptionType.NONE)
            .sortable(filterable && sorting)
            .defaultVisible(false)
            .fixed(false)
            .layoutSpan(DEFAULT_LAYOUT_SPAN)
            .layoutSpanMax(FilterFieldDefinition.recommendedLayoutSpanMax(valueKind))
            .submitTarget(submitTarget)
            .property(fieldKey)
            .advancedFilterable(filterable)
            .build();
    }

    /**
     * 展示名优先读 OpenAPI Schema 的 title，没有再用描述短标题，最后退回字段名
     *
     * @param field QueryDTO 字段
     * @return {@link String} 页面展示名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    private static String fieldNameOf(Field field) {
        String title = schemaAttribute(field, SCHEMA_TITLE);
        if (StringUtils.isNotBlank(title)) {
            return title;
        }
        return shortenDisplayName(StringUtils.defaultIfBlank(schemaAttribute(field, SCHEMA_DESCRIPTION), field.getName()));
    }

    /**
     * 按注解类名读取可选的 OpenAPI Schema 文案，SpringDoc 不存在时回退为字段名
     *
     * @param field     QueryDTO 字段
     * @param attribute Schema 属性名
     * @return {@link String} 注解值，未声明或依赖不可用时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    private static String schemaAttribute(Field field, String attribute) {
        try {
            return Arrays.stream(field.getDeclaredAnnotations())
                .filter(annotation -> SCHEMA_ANNOTATION.equals(annotation.annotationType().getName()))
                .findFirst()
                .map(annotation -> {
                    try {
                        return annotation.annotationType().getMethod(attribute).invoke(annotation);
                    } catch (ReflectiveOperationException exception) {
                        return null;
                    }
                })
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .orElse(null);
        } catch (LinkageError error) {
            return null;
        }
    }

    /**
     * 去掉 Schema 描述里的匹配规则和取值说明，只留筛选栏能直接展示的短标题
     *
     * @param description Schema 描述或字段名
     * @return {@link String} 短标题
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    private static String shortenDisplayName(String description) {
        int cut = StringUtils.indexOfAny(description, Chars.FULL_WIDTH_LEFT_PAREN, Chars.LEFT_PAREN,
            Chars.FULL_WIDTH_COLON, Chars.COLON);
        if (cut > 0) {
            return description.substring(0, cut).trim();
        }
        return description.trim();
    }

    /**
     * 读取集合的首个泛型参数，只有参数能直接表示为 Class 时才采用
     * 类型变量、通配符或未声明泛型时回退为 Long
     *
     * @param field QueryDTO 字段
     * @return {@link Class} 元素类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    private static Class<?> elementType(Field field) {
        Type genericType = field.getGenericType();
        if (genericType instanceof ParameterizedType parameterized
            && parameterized.getActualTypeArguments()[0] instanceof Class<?> element) {
            return unwrap(element);
        }
        // 无法直接取得元素 Class 时按 ID 列表的 Long 类型处理
        return Long.class;
    }

    /**
     * 转换已支持的原始类型，int、long、boolean 使用包装类，float、double 使用 BigDecimal
     * 其他类型原样返回，不覆盖所有 Java 原始类型
     *
     * @param type Java 类型
     * @return {@link Class} 转换后的类型；未匹配时为原类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    private static Class<?> unwrap(Class<?> type) {
        if (type == int.class) {
            return Integer.class;
        }
        if (type == long.class) {
            return Long.class;
        }
        if (type == boolean.class) {
            return Boolean.class;
        }
        // float/double 没有对应的筛选标量，跟 BigDecimal 走同一套 DECIMAL
        if (type == double.class || type == float.class) {
            return BigDecimal.class;
        }
        return type;
    }

    /**
     * 按已支持的 Java 类型推断标量类型，枚举和其他未匹配类型回退为 TEXT
     *
     * @param type 字段或集合元素类型
     * @return {@link FilterScalarType} 标量类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public static FilterScalarType scalarTypeOf(Class<?> type) {
        if (type == UUID.class) {
            return FilterScalarType.UUID;
        }
        if (type == Integer.class || type == int.class) {
            return FilterScalarType.INTEGER;
        }
        if (type == Long.class || type == long.class) {
            return FilterScalarType.LONG;
        }
        if (type == BigDecimal.class || type == Double.class || type == double.class
            || type == Float.class || type == float.class) {
            return FilterScalarType.DECIMAL;
        }
        if (type == Boolean.class || type == boolean.class) {
            return FilterScalarType.BOOLEAN;
        }
        if (type == LocalDate.class) {
            return FilterScalarType.DATE;
        }
        if (type == Instant.class) {
            return FilterScalarType.DATETIME;
        }
        // 枚举也先当 TEXT，展示成选项控件由 valueKind 决定，不在此处改比较类型
        return FilterScalarType.TEXT;
    }

}
