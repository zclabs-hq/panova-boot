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

package cn.zclabs.panova.modules.system.api.task;

import cn.zclabs.panova.modules.system.api.task.dto.TaskSubmitCommandDTO;

/**
 * 后台任务的跨模块入口；system 模块内部直接调用任务服务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
public interface SysTaskApi {

    /**
     * 以当前用户为发起人登记任务，事务提交后交给工作线程执行
     * 处理器默认不校验权限，调用方或自定义 prepare 必须完成校验
     *
     * @param dto 任务类型、关联单据和输入
     * @return {@link Long} 任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-22
     */
    Long submit(TaskSubmitCommandDTO dto);
}
