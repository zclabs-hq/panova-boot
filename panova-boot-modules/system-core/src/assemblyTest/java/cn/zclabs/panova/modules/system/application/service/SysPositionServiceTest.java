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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.modules.system.application.assembler.SysPositionAssembler;
import cn.zclabs.panova.modules.system.application.dto.position.SysPositionUpdateDTO;
import cn.zclabs.panova.modules.system.domain.entity.SysPosition;
import cn.zclabs.panova.modules.system.domain.repository.SysPositionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserPositionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 岗位更新：启停状态变化时清理岗位用户的权限缓存，让岗位带来的角色随之增减
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@ExtendWith(MockitoExtension.class)
class SysPositionServiceTest {
    @Mock(answer = Answers.RETURNS_MOCKS)
    private OperationLogRecorder operationLogRecorder;

    /**
     * 测试岗位 ID
     */
    private static final Long POSITION_ID = 11L;

    @Mock
    private SysPositionRepository sysPositionRepository;

    @Mock
    private SysPositionAssembler sysPositionAssembler;

    @Mock
    private SysPositionRoleService sysPositionRoleService;

    @Mock
    private SysDeptPositionService sysDeptPositionService;

    @Mock
    private UserContextCache userContextCache;

    @Mock
    private SysUserPositionRepository sysUserPositionRepository;

    @InjectMocks
    private SysPositionService sysPositionService;

    /**
     * 停用岗位后清理该岗位全部用户的权限缓存
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Test
    void updateEvictsPositionUsersWhenStatusChanges() {
        stubUpdate(1);
        when(sysUserPositionRepository.findUserIdsByPositionIds(List.of(POSITION_ID))).thenReturn(List.of(7L, 8L));

        sysPositionService.update(updateDTO(0));

        verify(userContextCache).evict(List.of(7L, 8L), null);
        verify(userContextCache).bumpStructureVersion(null);
    }

    /**
     * 只改名称等展示字段时不逐人清缓存，只递增结构版本
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Test
    void updateKeepsUserCachesWhenStatusUnchanged() {
        stubUpdate(1);

        sysPositionService.update(updateDTO(1));

        verify(sysUserPositionRepository, never()).findUserIdsByPositionIds(any());
        verify(userContextCache, never()).evict(anyCollection(), any());
        verify(userContextCache).bumpStructureVersion(null);
    }

    @Test
    void updateReportsConcurrentChangeAfterReadingPosition() {
        SysPosition before = new SysPosition();
        before.setId(POSITION_ID);
        before.setStatus(1);
        SysPosition entity = new SysPosition();
        entity.setId(POSITION_ID);
        entity.setVersion(0);
        entity.setStatus(0);
        when(sysPositionRepository.findById(POSITION_ID)).thenReturn(before);
        when(sysPositionAssembler.toUpdateEntity(any(SysPositionUpdateDTO.class))).thenReturn(entity);
        when(sysPositionRepository.update(entity)).thenReturn(false);

        BizException exception = assertThrows(BizException.class, () -> sysPositionService.update(updateDTO(0)));

        assertEquals(ResultCode.CONCURRENT_UPDATE, exception.getResultCode());
        verifyNoInteractions(userContextCache, sysUserPositionRepository, operationLogRecorder);
    }

    @Test
    void updateKeepsMissingPositionInaccessible() {
        when(sysPositionRepository.findById(POSITION_ID)).thenReturn(null);

        BizException exception = assertThrows(BizException.class, () -> sysPositionService.update(updateDTO(0)));

        assertEquals("common.row.not-accessible", exception.getMessageKey());
        verify(sysPositionRepository, never()).update(any());
        verifyNoInteractions(sysPositionAssembler, userContextCache, operationLogRecorder);
    }

    /**
     * 让岗位以指定状态存在，并让更新成功
     *
     * @param status 更新前的岗位状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void stubUpdate(int status) {
        SysPosition before = new SysPosition();
        before.setStatus(status);
        SysPosition entity = new SysPosition();
        when(sysPositionRepository.findById(POSITION_ID)).thenReturn(before);
        when(sysPositionAssembler.toUpdateEntity(any(SysPositionUpdateDTO.class))).thenReturn(entity);
        when(sysPositionRepository.update(entity)).thenReturn(true);
    }

    /**
     * 构造只带 ID 和状态的岗位更新请求
     *
     * @param status 提交的岗位状态
     * @return {@link SysPositionUpdateDTO} 岗位更新请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private static SysPositionUpdateDTO updateDTO(int status) {
        SysPositionUpdateDTO dto = new SysPositionUpdateDTO();
        dto.setId(POSITION_ID);
        dto.setStatus(status);
        return dto;
    }
}
