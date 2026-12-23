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

import cn.zclabs.panova.modules.system.api.task.SysTaskApi;
import cn.zclabs.panova.modules.system.api.task.dto.TaskSubmitCommandDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 后台任务对外接口实现，供其他业务模块提交任务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-23
 */
@Service
@RequiredArgsConstructor
public class SysTaskApiService implements SysTaskApi {

    private final SysTaskService sysTaskService;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    @Override
    public Long submit(TaskSubmitCommandDTO dto) {
        return sysTaskService.submit(dto);
    }
}
