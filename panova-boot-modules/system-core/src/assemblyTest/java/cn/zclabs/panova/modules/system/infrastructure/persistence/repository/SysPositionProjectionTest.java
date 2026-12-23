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

package cn.zclabs.panova.modules.system.infrastructure.persistence.repository;

import cn.zclabs.panova.modules.system.controller.vo.position.SysPositionVO;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;

/**
 * 岗位绑定投影遇到重复键时拒绝
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
class SysPositionProjectionTest {

    @Test
    void bindingLookupRejectsDuplicateKeys() {
        SysPositionRepositoryImpl repository = spy(new SysPositionRepositoryImpl(null, null, null));
        SysPositionVO first = SysPositionVO.builder().id(1L).name("first").build();
        SysPositionVO duplicate = SysPositionVO.builder().id(1L).name("duplicate").build();
        doReturn(List.of(first, duplicate)).when(repository).findVOByIds(List.of(1L));
        assertThrows(IllegalStateException.class, () -> repository.findUniqueVOMapByIds(List.of(1L)));
    }

    @Test
    void emptyProjectionRemainsEmpty() {
        SysPositionRepositoryImpl repository = new SysPositionRepositoryImpl(null, null, null);
        assertEquals(0, repository.findUniqueVOMapByIds(List.of()).size());
    }
}
