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

package cn.zclabs.panova.modules.system.api.recyclebin;

import cn.zclabs.panova.modules.system.api.recyclebin.dto.RecycleBinRecordCommandDTO;

/**
 * 跨模块回收站写入接口，由 {@code system-core} 实现
 * 业务模块在逻辑删除的同一事务内调用 {@link #record(RecycleBinRecordCommandDTO)} 登记回收站摘要
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
public interface SysRecycleBinApi {

    /**
     * 登记一条回收站记录；若同工作区、同业务类型与业务 ID 已存在可恢复记录则幂等更新
     *
     * @param command 回收站写入命令
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    void record(RecycleBinRecordCommandDTO command);
}
