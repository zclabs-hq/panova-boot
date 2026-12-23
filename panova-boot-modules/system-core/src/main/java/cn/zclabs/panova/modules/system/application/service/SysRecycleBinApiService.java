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

import cn.zclabs.panova.modules.system.api.recyclebin.SysRecycleBinApi;
import cn.zclabs.panova.modules.system.api.recyclebin.dto.RecycleBinRecordCommandDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 跨模块回收站接口实现，供其他业务模块在逻辑删除事务内登记回收站记录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Service
@RequiredArgsConstructor
public class SysRecycleBinApiService implements SysRecycleBinApi {

    private final SysRecycleBinService sysRecycleBinService;

    @Override
    public void record(RecycleBinRecordCommandDTO command) {
        sysRecycleBinService.record(command);
    }
}
