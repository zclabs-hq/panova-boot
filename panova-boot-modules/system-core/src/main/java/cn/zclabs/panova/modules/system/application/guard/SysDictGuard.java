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

package cn.zclabs.panova.modules.system.application.guard;

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.domain.entity.SysDict;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * 校验字典及其字典项的写入归属
 * <p>
 * 平台后台可写入平台字典（{@code tenant_id} 为空），租户工作区只能写入本租户的字典
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Component
public class SysDictGuard {

    /**
     * 比较目标字典的租户 ID 和当前会话的租户 ID
     *
     * @param dict 目标字典；传入 {@code null} 时跳过归属校验，由调用方处理字典缺失
     * @throws BizException 字典归属不允许当前会话写入时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public void assertWritable(SysDict dict) {
        if (dict == null || Objects.equals(dict.getTenantId(), UserContextHolder.tenantId())) {
            return;
        }
        throw BizException.i18n(dict.getTenantId() == null
            ? "system.dict.platform-owned.write-forbidden"
            : "common.row.not-accessible");
    }
}
