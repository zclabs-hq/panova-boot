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

package cn.zclabs.panova.modules.system.application.dto;

import cn.zclabs.panova.modules.system.application.dto.coderule.SysCodeSequenceSetDTO;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 设置当前流水值请求的校验：条数上限、空项、必填值和周期值长度
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
class SysCodeSequenceSetDTOValidationTest {

    /**
     * Bean Validation 校验器
     */
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void acceptsTheMaximumNumberOfItems() {
        List<SysCodeSequenceSetDTO.Item> items = IntStream.range(0, SysCodeSequenceSetDTO.MAX_ITEMS)
            .mapToObj(i -> new SysCodeSequenceSetDTO.Item("20261011", Map.of(), (long) i)).toList();

        assertTrue(validator.validate(new SysCodeSequenceSetDTO("sales.order", items)).isEmpty());
    }

    @Test
    void rejectsMoreThanTheMaximumNumberOfItems() {
        List<SysCodeSequenceSetDTO.Item> items = IntStream.range(0, SysCodeSequenceSetDTO.MAX_ITEMS + 1)
            .mapToObj(i -> new SysCodeSequenceSetDTO.Item("20261011", Map.of(), (long) i)).toList();

        assertEquals(1, validator.validate(new SysCodeSequenceSetDTO("sales.order", items)).size());
    }

    @Test
    void rejectsEmptyListNullItemMissingValueAndLongPeriod() {
        assertEquals(1, validator.validate(new SysCodeSequenceSetDTO("sales.order", List.of())).size());
        assertEquals(1, validator.validate(new SysCodeSequenceSetDTO("sales.order", Collections.singletonList(null))).size());
        assertEquals(1, validator.validate(new SysCodeSequenceSetDTO("sales.order",
            List.of(new SysCodeSequenceSetDTO.Item("20261011", Map.of(), null)))).size());
        assertEquals(1, validator.validate(new SysCodeSequenceSetDTO("sales.order",
            List.of(new SysCodeSequenceSetDTO.Item("x".repeat(SysCodeSequenceSetDTO.MAX_PERIOD_LENGTH + 1), Map.of(),
                1L)))).size());
        assertEquals(1, validator.validate(new SysCodeSequenceSetDTO(" ",
            List.of(new SysCodeSequenceSetDTO.Item("20261011", Map.of(), 1L)))).size());
    }
}
