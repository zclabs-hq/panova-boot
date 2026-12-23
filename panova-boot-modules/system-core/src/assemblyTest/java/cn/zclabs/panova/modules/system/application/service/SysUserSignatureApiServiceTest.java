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

import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 跨模块读取当前签名的测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-16
 */
class SysUserSignatureApiServiceTest {

    /**
     * 用户仓储替身
     */
    private final SysUserRepository users = mock(SysUserRepository.class);

    /**
     * 文件用例替身
     */
    private final SysFileService files = mock(SysFileService.class);

    /**
     * 被测接口
     */
    private final SysUserSignatureApiService api = new SysUserSignatureApiService(users, files);

    @Test
    void returnsCurrentFileIdOnlyWhileTheFileIsAvailable() {
        SysUser user = new SysUser();
        user.setSignatureFileId(100L);
        SysFile file = new SysFile();
        file.setId(100L);
        when(users.findById(7L)).thenReturn(user);

        assertThat(api.getCurrentFileId(7L)).isNull();

        when(files.getInternalFile(100L, null)).thenReturn(file);
        assertThat(api.getCurrentFileId(7L)).isEqualTo(100L);
    }

    @Test
    void returnsNullWithoutUserOrSignature() {
        when(users.findById(8L)).thenReturn(new SysUser());

        assertThat(api.getCurrentFileId(null)).isNull();
        assertThat(api.getCurrentFileId(9L)).isNull();
        assertThat(api.getCurrentFileId(8L)).isNull();
    }
}
