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

package cn.zclabs.panova.common.validation;

import cn.zclabs.panova.common.enums.ContractEnum;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Set;

/**
 * {@link InEnum} 的校验实现，初始化时把枚举取值转成字符串集合，数字和字符串入参都按字符串比较
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
public class InEnumValidator implements ConstraintValidator<InEnum, Object> {

    /**
     * 枚举全部取值的字符串形式
     */
    private Set<String> allowedValues;

    /**
     * 读取枚举的全部取值
     *
     * @param annotation 校验注解
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @Override
    public void initialize(InEnum annotation) {
        Field field = findField(annotation.value(), annotation.code());
        Set<String> values = new HashSet<>();
        for (Enum<?> constant : annotation.value().getEnumConstants()) {
            values.add(field == null ? constant.name() : String.valueOf(readField(field, constant)));
        }
        this.allowedValues = Set.copyOf(values);
    }

    /**
     * 空值通过，其余按字符串比较
     *
     * @param value   入参
     * @param context 校验上下文
     * @return {@code boolean} 属于枚举取值或为空时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @Override
    public boolean isValid(Object value, ConstraintValidatorContext context) {
        return value == null || allowedValues.contains(String.valueOf(value));
    }

    /**
     * 查找比较的字段；默认的 code 字段不存在时返回 {@code null}，表示比较常量名
     *
     * @param enumType  枚举类
     * @param fieldName 字段名
     * @return {@link Field} 字段；比较常量名时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private static Field findField(Class<?> enumType, String fieldName) {
        try {
            Field field = enumType.getDeclaredField(fieldName);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException exception) {
            if (ContractEnum.DEFAULT_CODE.equals(fieldName)) {
                return null;
            }
            throw new IllegalStateException("枚举 %s 没有字段 %s".formatted(enumType.getName(), fieldName), exception);
        }
    }

    /**
     * 读取常量的字段值
     *
     * @param field    字段
     * @param constant 枚举常量
     * @return {@link Object} 字段值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private static Object readField(Field field, Enum<?> constant) {
        try {
            return field.get(constant);
        } catch (IllegalAccessException exception) {
            throw new IllegalStateException("无法读取枚举 %s.%s 的值".formatted(
                constant.getDeclaringClass().getName(), constant.name()), exception);
        }
    }
}
