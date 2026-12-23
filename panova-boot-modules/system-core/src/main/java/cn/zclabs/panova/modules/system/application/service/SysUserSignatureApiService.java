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

import cn.zclabs.panova.modules.system.api.user.SysUserSignatureApi;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 供工作流等模块读取用户当前的手写签名
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-16
 */
@Service
@RequiredArgsConstructor
public class SysUserSignatureApiService implements SysUserSignatureApi {

    private final SysUserRepository sysUserRepository;

    private final SysFileService sysFileService;

    /**
     * {@inheritDoc}
     * 签名存放在平台工作区，租户身份下调用也按平台核对文件
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @Override
    public Long getCurrentFileId(Long userId) {
        SysUser user = userId == null ? null : sysUserRepository.findById(userId);
        if (user == null) {
            return null;
        }
        SysFile file = sysFileService.getInternalFile(user.getSignatureFileId(), null);
        return file == null ? null : file.getId();
    }
}
