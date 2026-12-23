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

package cn.zclabs.panova.modules.system.controller;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.application.service.SysIdentityBindingService;
import cn.zclabs.panova.modules.system.application.service.SysTenantInvitationService;
import cn.zclabs.panova.modules.system.application.service.SysTenantUserService;
import cn.zclabs.panova.modules.system.application.service.SysUserPreferenceService;
import cn.zclabs.panova.modules.system.application.service.SysUserService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 上传签名时的类型和大小检查
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-16
 */
class SysUserControllerSignatureTest {

    /**
     * 用户用例替身
     */
    private final SysUserService sysUserService = mock(SysUserService.class);

    /**
     * 被测控制器
     */
    private final SysUserController controller = new SysUserController(mock(SysIdentityBindingService.class),
        mock(SysTenantInvitationService.class), mock(SysTenantUserService.class),
        mock(SysUserPreferenceService.class), sysUserService);

    @Test
    void pngWithinTheLimitIsSaved() throws Exception {
        byte[] content = new byte[512 * 1024];

        controller.updateCurrentSignature(new MockMultipartFile("file", "a.png", "image/png", content), 2);

        verify(sysUserService).updateCurrentSignature(content, 2);
    }

    @Test
    void otherTypesAreRejected() {
        var jpeg = new MockMultipartFile("file", "a.jpg", "image/jpeg", new byte[]{1});

        assertRejected(jpeg, "system.user.signature.type");
    }

    @Test
    void emptyOrOversizedImagesAreRejected() {
        assertRejected(new MockMultipartFile("file", "a.png", "image/png", new byte[0]),
            "system.user.signature.too-large");
        assertRejected(new MockMultipartFile("file", "a.png", "image/png", new byte[512 * 1024 + 1]),
            "system.user.signature.too-large");
    }

    /**
     * 断言上传以指定原因拒绝，且没有进入保存
     *
     * @param file       上传的文件
     * @param messageKey 期望的 i18n 键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private void assertRejected(MockMultipartFile file, String messageKey) {
        assertThatThrownBy(() -> controller.updateCurrentSignature(file, 0))
            .isInstanceOfSatisfying(BizException.class, error -> assertThat(error.getMessageKey()).isEqualTo(messageKey));
        verify(sysUserService, never()).updateCurrentSignature(any(), any());
    }
}
