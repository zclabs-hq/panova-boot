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

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.application.assembler.SysUserAssembler;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserSignatureVO;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 当前用户读取、更换和删除手写签名的测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-16
 */
@ExtendWith(MockitoExtension.class)
class SysUserServiceSignatureTest {

    /**
     * 当前用户 ID
     */
    private static final Long USER_ID = 7L;

    /**
     * 最小的 PNG 文件头加一个字节的内容
     */
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0};

    @Mock(answer = Answers.RETURNS_MOCKS)
    private OperationLogRecorder operationLogRecorder;

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private SysFileService sysFileService;

    @Mock
    private SysUserAssembler sysUserAssembler;

    @InjectMocks
    private SysUserService sysUserService;

    @BeforeEach
    void setUp() {
        UserContextHolder.set(userContext());
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void signatureReturnsAccountVersionWhenNotSet() {
        when(sysUserRepository.findById(USER_ID)).thenReturn(user(null));

        assertThat(sysUserService.getCurrentSignature()).isEqualTo(new SysUserSignatureVO(null, null, 0));
        assertThatThrownBy(() -> sysUserService.getCurrentSignatureContent())
            .isInstanceOfSatisfying(BizException.class,
                error -> assertThat(error.getMessageKey()).isEqualTo("system.user.signature.not-found"));
    }

    @Test
    void ownerReadsCurrentSignatureFromPlatformWorkspace() {
        SysFile file = signatureFile(100L);
        SysUserSignatureVO expected = new SysUserSignatureVO(100L, file.getCreatedAt(), 0);
        when(sysUserRepository.findById(USER_ID)).thenReturn(user(100L));
        when(sysFileService.getInternalFile(100L, null)).thenReturn(file);
        when(sysUserAssembler.toSignatureVO(file)).thenReturn(expected);

        assertThat(sysUserService.getCurrentSignature()).isEqualTo(expected);
        sysUserService.getCurrentSignatureContent();
        verify(sysFileService).openInternal(file);
    }

    @Test
    void replacingSignatureKeepsOldFile() {
        SysFile created = signatureFile(101L);
        when(sysUserRepository.findById(USER_ID)).thenReturn(user(100L));
        when(sysFileService.createSignature(USER_ID, PNG)).thenReturn(fileVO());
        when(sysUserRepository.updateSignatureFileId(USER_ID, 101L, 0)).thenReturn(true);
        when(sysFileService.getInternalFile(101L, null)).thenReturn(created);
        when(sysUserAssembler.toSignatureVO(created))
            .thenReturn(new SysUserSignatureVO(101L, created.getCreatedAt(), 1));

        SysUserSignatureVO saved = sysUserService.updateCurrentSignature(PNG, 0);

        assertThat(saved.fileId()).isEqualTo(101L);
        assertThat(saved.version()).isEqualTo(1);
        verify(sysUserRepository).updateSignatureFileId(USER_ID, 101L, 0);
        verify(sysFileService, never()).remove(any(), anyList());
    }

    @Test
    void removingSignatureOnlyClearsTheColumn() {
        when(sysUserRepository.findById(USER_ID)).thenReturn(user(100L));
        when(sysUserRepository.updateSignatureFileId(USER_ID, null, 0)).thenReturn(true);

        SysUserSignatureVO result = sysUserService.removeCurrentSignature(0);

        assertThat(result).isEqualTo(new SysUserSignatureVO(null, null, 1));
        verify(sysUserRepository).updateSignatureFileId(USER_ID, null, 0);
        verifyNoInteractions(sysFileService);
    }

    /**
     * 构造用户
     *
     * @param signatureFileId 当前签名文件 ID
     * @return {@link SysUser} 用户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private static SysUser user(Long signatureFileId) {
        SysUser user = new SysUser();
        user.setId(USER_ID);
        user.setAccount("zhang");
        user.setSignatureFileId(signatureFileId);
        user.setVersion(0);
        return user;
    }

    /**
     * 构造平台工作区的签名文件
     *
     * @param id 文件 ID
     * @return {@link SysFile} 签名文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private static SysFile signatureFile(Long id) {
        SysFile file = new SysFile();
        file.setId(id);
        file.setCreatedAt(Instant.parse("2026-11-05T08:00:00Z"));
        return file;
    }

    /**
     * 构造登记后的文件结果
     *
     * @return {@link SysFileVO} 文件结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private static SysFileVO fileVO() {
        return SysFileVO.builder().id(101L).build();
    }

    /**
     * 构造指定用户的登录上下文
     *
     * @return {@link UserContext} 登录上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private static UserContext userContext() {
        return new UserContext(USER_ID, "u" + USER_ID, "用户" + USER_ID, null, null, List.of(), List.of(), List.of(), null,
            null, List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null);
    }
}
