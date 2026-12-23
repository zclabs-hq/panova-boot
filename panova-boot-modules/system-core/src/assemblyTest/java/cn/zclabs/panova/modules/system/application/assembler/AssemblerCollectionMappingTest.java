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

package cn.zclabs.panova.modules.system.application.assembler;

import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserDO;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 共享集合映射配置测试，覆盖 null 输入、单个对象和集合元素的处理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class AssemblerCollectionMappingTest {

    /**
     * 使用共享配置的用户转换器
     */
    private final SysUserAssembler assembler = new SysUserAssemblerImpl();

    @Test
    void returnsEmptyCollectionsForNullInputs() {
        assertEquals(List.of(), assembler.toVOList(null));
        assertEquals(List.of(), assembler.toEntityList(null));
        assertEquals(List.of(), assembler.toDOList(null));
    }

    @Test
    void preservesNullForMissingSingleObjects() {
        assertNull(assembler.toVO((SysUserDO) null));
        assertNull(assembler.toEntity(null));
        assertNull(assembler.toDO(null));
    }

    @Test
    void preservesNullElementsInCollections() {
        assertEquals(Collections.singletonList(null), assembler.toVOList(Collections.singletonList(null)));
    }
}
