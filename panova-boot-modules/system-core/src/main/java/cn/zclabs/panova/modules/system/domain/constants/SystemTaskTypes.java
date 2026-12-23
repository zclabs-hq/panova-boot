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

package cn.zclabs.panova.modules.system.domain.constants;

import cn.zclabs.panova.modules.system.api.enums.TaskTypeSource;
import cn.zclabs.panova.modules.system.api.task.spi.TaskType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * system 模块声明的后台任务类型，名称词条为 {@code task.type.system.<编码>}；新增类型先在 {@link TaskTypeSource} 增加常量
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SystemTaskTypes {

    /**
     * 单据文件上传，由浏览器执行；后端接收原件或核对直传对象，到期时清理未登记的对象
     */
    public static final TaskType FILE_UPLOAD = TaskType.of(TaskTypeSource.SYSTEM_FILE_UPLOAD);

    /**
     * 单据文件打包下载，由后端生成 zip
     */
    public static final TaskType FILE_ZIP = TaskType.of(TaskTypeSource.SYSTEM_FILE_ZIP);
}
