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
import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.*;

/**
 * 校验入参属于某个枚举的取值，空值视为通过，必填另加 {@code @NotNull}
 * <p>
 * 取值规则与 {@link ContractEnum} 一致：有 {@link #code()} 指定的字段时比较该字段，默认字段 code 不存在时比较常量名
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
@Documented
@Constraint(validatedBy = InEnumValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface InEnum {

    /**
     * 取值所属的枚举
     *
     * @return {@link Class} 枚举类
     */
    Class<? extends Enum<?>> value();

    /**
     * 比较的字段名，默认是 code；枚举没有 code 字段时比较常量名
     *
     * @return {@link String} 枚举字段名
     */
    String code() default ContractEnum.DEFAULT_CODE;

    /**
     * 校验失败时的提示
     *
     * @return {@link String} 提示或 i18n 键
     */
    String message() default "{common.validation.enum.invalid}";

    /**
     * 校验分组
     *
     * @return {@link Class} 分组
     */
    Class<?>[] groups() default {};

    /**
     * 附加信息
     *
     * @return {@link Class} 附加信息类型
     */
    Class<? extends Payload>[] payload() default {};
}
