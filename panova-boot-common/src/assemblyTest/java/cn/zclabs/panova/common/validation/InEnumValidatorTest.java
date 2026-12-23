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

import cn.zclabs.panova.modules.system.application.dto.user.SysUserProfileUpdateDTO;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 枚举取值校验：属于枚举字段值或为空时通过，其余失败并使用注解上的提示
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class InEnumValidatorTest {

    /**
     * 校验器工厂
     */
    private static ValidatorFactory factory;

    /**
     * 校验器
     */
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    @Test
    void genderMustBeUserGenderValue() {
        assertThat(validate(1)).isEmpty();
        assertThat(validate(null)).isEmpty();
        assertThat(validate(3)).singleElement()
            .extracting(ConstraintViolation::getMessageTemplate).isEqualTo("{system.user.validation.gender.invalid}");
    }

    /**
     * 只设置性别后校验资料修改入参
     *
     * @param gender 性别
     * @return {@link Set} 校验结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private static Set<ConstraintViolation<SysUserProfileUpdateDTO>> validate(Integer gender) {
        SysUserProfileUpdateDTO dto = new SysUserProfileUpdateDTO();
        dto.setVersion(0);
        dto.setGender(gender);
        return validator.validate(dto);
    }
}
