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
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.modules.system.domain.entity.SysDict;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 字典写入按当前会话的工作区校验归属
 * 平台会话只能写平台字典，租户会话只能写本租户字典
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
class SysDictGuardTest {

    /**
     * 字典归属校验器
     */
    private final SysDictGuard guard = new SysDictGuard();

    @AfterEach
    void clearContext() {
        UserContextHolder.clear();
    }

    @Test
    void platformSessionWritesPlatformDict() {
        WorkspaceTestSupport.enter(null);

        assertThatCode(() -> guard.assertWritable(dict(null))).doesNotThrowAnyException();
    }

    @Test
    void platformSessionCannotWriteTenantDict() {
        WorkspaceTestSupport.enter(null);

        assertThatThrownBy(() -> guard.assertWritable(dict(8L)))
            .hasFieldOrPropertyWithValue("messageKey", "common.row.not-accessible");
    }

    @Test
    void tenantSessionWritesOwnDict() {
        WorkspaceTestSupport.enter(8L);

        assertThatCode(() -> guard.assertWritable(dict(8L))).doesNotThrowAnyException();
    }

    @Test
    void tenantSessionCannotWritePlatformDict() {
        WorkspaceTestSupport.enter(8L);

        assertThatThrownBy(() -> guard.assertWritable(dict(null)))
            .hasFieldOrPropertyWithValue("messageKey", "system.dict.platform-owned.write-forbidden");
    }

    @Test
    void tenantSessionCannotWriteOtherTenantDict() {
        WorkspaceTestSupport.enter(8L);

        assertThatThrownBy(() -> guard.assertWritable(dict(9L)))
            .hasFieldOrPropertyWithValue("messageKey", "common.row.not-accessible");
    }

    /**
     * 构造归属指定租户的字典
     *
     * @param tenantId 租户 ID，平台字典为 {@code null}
     * @return {@link SysDict} 字典实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    private static SysDict dict(Long tenantId) {
        SysDict dict = SysDict.builder().code("sample").name("示例").tenantId(tenantId).build();
        dict.setId(1L);
        return dict;
    }
}
