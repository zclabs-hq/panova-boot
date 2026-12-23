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

package cn.zclabs.panova.modules.sales.application.dto.order;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 销售订单金额 Bean Validation：非负 + NUMERIC(18,2)
 *
 * @since 1.0.0 - 2026-09-06
 */
class SalesOrderAmountValidationTest {

    /**
     * 创建测试校验器的 Bean Validation 工厂
     */
    private static ValidatorFactory factory;
    /**
     * 验证请求对象字段约束的校验器
     */
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    @Test
    void createAcceptsBoundaryAmount() {
        SalesOrderCreateDTO dto = validCreate();
        dto.setAmount(new BigDecimal("9999999999999999.99"));
        assertTrue(validator.validate(dto).isEmpty());
    }

    @Test
    void createRejectsNegativeAmount() {
        SalesOrderCreateDTO dto = validCreate();
        dto.setAmount(new BigDecimal("-0.01"));
        Set<ConstraintViolation<SalesOrderCreateDTO>> violations = validator.validate(dto);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(item -> item.getPropertyPath().toString().equals("amount")));
    }

    @Test
    void createRejectsTooManyFractionDigits() {
        SalesOrderCreateDTO dto = validCreate();
        dto.setAmount(new BigDecimal("1.001"));
        Set<ConstraintViolation<SalesOrderCreateDTO>> violations = validator.validate(dto);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(item -> item.getPropertyPath().toString().equals("amount")));
    }

    @Test
    void createRejectsTooManyIntegerDigits() {
        SalesOrderCreateDTO dto = validCreate();
        dto.setAmount(new BigDecimal("10000000000000000.00"));
        Set<ConstraintViolation<SalesOrderCreateDTO>> violations = validator.validate(dto);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(item -> item.getPropertyPath().toString().equals("amount")));
    }

    @Test
    void updateRejectsNegativeAmount() {
        SalesOrderUpdateDTO dto = validUpdate();
        dto.setAmount(new BigDecimal("-1"));
        Set<ConstraintViolation<SalesOrderUpdateDTO>> violations = validator.validate(dto);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(item -> item.getPropertyPath().toString().equals("amount")));
    }

    private static SalesOrderCreateDTO validCreate() {
        SalesOrderCreateDTO dto = new SalesOrderCreateDTO();
        dto.setOrgId(1L);
        dto.setDeptId(1L);
        dto.setBillType("STANDARD");
        dto.setAmount(new BigDecimal("10.00"));
        return dto;
    }

    private static SalesOrderUpdateDTO validUpdate() {
        SalesOrderUpdateDTO dto = new SalesOrderUpdateDTO();
        dto.setId(1L);
        dto.setVersion(1);
        dto.setOrgId(1L);
        dto.setDeptId(1L);
        dto.setBillType("STANDARD");
        dto.setAmount(new BigDecimal("10.00"));
        return dto;
    }
}
