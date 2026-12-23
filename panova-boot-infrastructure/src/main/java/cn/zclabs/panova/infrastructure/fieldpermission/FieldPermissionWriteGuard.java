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

package cn.zclabs.panova.infrastructure.fieldpermission;

import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.PropertyAccessorFactory;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 字段级写保护：业务更新前比对原记录与提交内容，受控字段被改动且当前身份不可编辑时拒绝
 * <p>
 * 受控字段取自 {@link FieldPermissionRegistry} 的资源元数据，原记录与提交对象按同名属性读取；提交值为 {@code null} 视为未提交
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FieldPermissionWriteGuard {

    private final FieldPermissionAuthorizer authorizer;

    private final FieldPermissionRegistry registry;

    /**
     * 校验新增提交内容没有为当前身份不可编辑的受控字段传入非空值
     *
     * @param resourceCode 资源编码
     * @param submitted    本次新增提交的命令或 DTO，属性名与资源受控字段一致
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public void assertCreatable(String resourceCode, Object submitted) {
        assertCreatableBatch(resourceCode, submitted == null ? List.of() : List.of(submitted));
    }

    /**
     * 批量校验新增或导入提交内容没有为当前身份不可编辑的受控字段传入非空值，同一批次只读取一次字段权限
     *
     * @param resourceCode   资源编码
     * @param submittedItems 待校验的新增命令集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public void assertCreatableBatch(String resourceCode, Collection<?> submittedItems) {
        if (ObjectUtils.isEmpty(submittedItems)) {
            return;
        }
        Optional<FieldPermissionRegistry.ResourceMetadata> resource = registry.findByCode(resourceCode);
        if (resource.isEmpty()) {
            return;
        }
        Map<String, FieldPermissionLevel> levels = authorizer.getResourceLevels(resourceCode);
        var restricted = resource.get().fields().stream()
            .filter(field -> levelOf(levels, field) != FieldPermissionLevel.EDITABLE)
            .toList();
        if (restricted.isEmpty()) {
            return;
        }
        for (Object item : submittedItems) {
            if (item == null) {
                continue;
            }
            BeanWrapper after = PropertyAccessorFactory.forBeanPropertyAccess(item);
            for (var field : restricted) {
                if (isSubmittedForCreate(readProperty(after, item, field.fieldKey()))) {
                    rejectWrite(resourceCode, field, levelOf(levels, field));
                }
            }
        }
    }

    /**
     * 校验指定受控字段集均处于当前身份可编辑状态，用于导入等尚无具体记录的操作
     *
     * @param resourceCode 资源编码
     * @param fieldKeys    需要校验可编辑性的受控字段名集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public void assertFieldsEditable(String resourceCode, Collection<String> fieldKeys) {
        // 1. 校验入参并查找字段权限资源元数据，未登记资源直接放行
        if (ObjectUtils.isEmpty(fieldKeys)) {
            return;
        }
        Optional<FieldPermissionRegistry.ResourceMetadata> resource = registry.findByCode(resourceCode);
        if (resource.isEmpty()) {
            return;
        }

        // 2. 加载当前身份的字段权限级别，并按字段键索引受控字段定义
        Map<String, FieldPermissionLevel> levels = authorizer.getResourceLevels(resourceCode);
        Map<String, FieldPermissionRegistry.FieldMetadata> metadataByKey = resource.get().fields().stream()
            .collect(Collectors.toMap(
                FieldPermissionRegistry.FieldMetadata::fieldKey,
                Function.identity(),
                (left, right) -> left));

        // 3. 核验目标字段是否均处于可编辑状态，命中不可编辑字段时拒绝写入
        fieldKeys.stream()
            .map(metadataByKey::get)
            .filter(Objects::nonNull)
            .filter(field -> levelOf(levels, field) != FieldPermissionLevel.EDITABLE)
            .findFirst()
            .ifPresent(field -> rejectWrite(resourceCode, field, levelOf(levels, field)));
    }

    /**
     * 校验提交内容没有改动当前身份不可编辑的受控字段
     * <p>
     * {@link FieldPermissionLevel#HIDDEN} 字段提交任何非空值均拒绝，防止通过探测相等值反推隐藏内容；
     * {@link FieldPermissionLevel#READ_ONLY} 字段允许携带与原值相等的值
     *
     * @param resourceCode 资源编码
     * @param current      数据库中的原记录
     * @param submitted    本次提交的更新内容，属性名与原记录一致
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public void assertEditable(String resourceCode, Object current, Object submitted) {
        Optional<FieldPermissionRegistry.ResourceMetadata> resource = registry.findByCode(resourceCode);
        if (resource.isEmpty() || current == null || submitted == null) {
            return;
        }
        Map<String, FieldPermissionLevel> levels = authorizer.getResourceLevels(resourceCode);
        BeanWrapper before = PropertyAccessorFactory.forBeanPropertyAccess(current);
        BeanWrapper after = PropertyAccessorFactory.forBeanPropertyAccess(submitted);
        resource.get().fields().stream()
            .filter(field -> isWriteBlocked(levelOf(levels, field), before, current, after, submitted, field.fieldKey()))
            .findFirst()
            .ifPresent(field -> rejectWrite(resourceCode, field, levelOf(levels, field)));
    }

    /**
     * 判断单个受控字段在更新时是否应拦截：可编辑放行，隐藏字段禁止传任何非空值，只读字段仅拦截值变更
     *
     * @param level     当前身份持有的字段权限级别
     * @param before    原记录属性访问器
     * @param current   数据库中的原记录
     * @param after     提交对象属性访问器
     * @param submitted 本次提交的更新内容
     * @param fieldKey  受控字段属性名
     * @return {@code boolean} 违反字段写保护时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static boolean isWriteBlocked(FieldPermissionLevel level,
                                          BeanWrapper before, Object current,
                                          BeanWrapper after, Object submitted,
                                          String fieldKey) {
        if (level == FieldPermissionLevel.EDITABLE) {
            return false;
        }
        Object submittedValue = readProperty(after, submitted, fieldKey);
        if (level == FieldPermissionLevel.HIDDEN) {
            return submittedValue != null;
        }
        return isChanged(readProperty(before, current, fieldKey), submittedValue);
    }

    /**
     * 读取字段对当前身份的权限级别，未显式配置时按字段是否支持编辑取默认级别
     *
     * @param levels 当前身份的字段权限级别映射
     * @param field  受控字段元数据
     * @return {@link FieldPermissionLevel} 生效的字段权限级别
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static FieldPermissionLevel levelOf(Map<String, FieldPermissionLevel> levels,
                                                FieldPermissionRegistry.FieldMetadata field) {
        return Objects.requireNonNullElse(levels.get(field.fieldKey()), field.defaultLevel());
    }

    /**
     * 记录字段写保护拦截日志并抛出无权限异常
     *
     * @param resourceCode 资源编码
     * @param field        受控字段元数据
     * @param level        当前身份持有的字段权限级别
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static void rejectWrite(String resourceCode, FieldPermissionRegistry.FieldMetadata field,
                                    FieldPermissionLevel level) {
        log.warn("字段级写保护拦截, resourceCode={}, fieldKey={}, level={}", resourceCode, field.fieldKey(), level);
        throw BizException.i18n(ResultCode.DATA_PERMISSION_DENIED,
            "common.field-permission.not-editable", I18nUtils.getMessage(field.labelKey()));
    }

    /**
     * 读取属性值，普通 Bean 无可读属性时若对象为 Java record 则回退读取同名组件访问器
     *
     * @param wrapper  属性访问器
     * @param target   目标对象
     * @param property 属性名
     * @return {@link Object} 属性值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static Object readProperty(BeanWrapper wrapper, Object target, String property) {
        if (wrapper.isReadableProperty(property)) {
            return wrapper.getPropertyValue(property);
        }
        Class<?> type = target.getClass();
        if (!type.isRecord()) {
            return null;
        }
        for (RecordComponent component : type.getRecordComponents()) {
            if (component.getName().equals(property)) {
                try {
                    Method accessor = component.getAccessor();
                    accessor.trySetAccessible();
                    return accessor.invoke(target);
                } catch (ReflectiveOperationException ex) {
                    throw new IllegalStateException(
                        "读取 record 受控属性失败: %s.%s".formatted(type.getName(), property), ex);
                }
            }
        }
        return null;
    }

    /**
     * 判断新增提交的字段值是否显式赋值；空值或空白字符串视为未提交
     *
     * @param after 提交值
     * @return {@code boolean} 有显式赋值时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static boolean isSubmittedForCreate(Object after) {
        if (after == null) {
            return false;
        }
        if (after instanceof CharSequence text) {
            return StringUtils.isNotBlank(text);
        }
        return true;
    }

    /**
     * 判断提交值是否改动了原值；未提交视为未改动，金额等数值按大小比较，忽略小数尾零
     *
     * @param before 原值
     * @param after  提交值
     * @return {@code boolean} 有改动时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static boolean isChanged(Object before, Object after) {
        if (after == null) {
            return false;
        }
        if (before instanceof BigDecimal left && after instanceof BigDecimal right) {
            return left.compareTo(right) != 0;
        }
        return !Objects.equals(before, after);
    }
}
