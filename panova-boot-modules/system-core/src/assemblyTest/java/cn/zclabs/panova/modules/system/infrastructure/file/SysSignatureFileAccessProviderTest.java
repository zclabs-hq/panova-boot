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

package cn.zclabs.panova.modules.system.infrastructure.file;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.security.BizAccessProvider;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.modules.system.domain.constants.SystemFileTypes;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 手写签名只允许本人读写的测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-16
 */
class SysSignatureFileAccessProviderTest {

    /**
     * 被测判断
     */
    private final SysSignatureFileAccessProvider provider = new SysSignatureFileAccessProvider();

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void onlyOwnerCanReadAndWrite() {
        UserContextHolder.set(new UserContext(7L, "u7", "用户7", null, null, List.of(), List.of(), List.of(), null,
            null, List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));

        assertThat(provider.businessType()).isEqualTo(SystemFileTypes.SIGNATURE);
        assertThat(provider.canRead(7L)).isTrue();
        assertThat(provider.canWrite(7L)).isTrue();
        assertThat(provider.canRead(8L)).isFalse();
        assertThat(provider.canWrite(8L)).isFalse();
        assertThat(provider.canRead(null)).isFalse();
    }

    @Test
    void signatureDoesNotJoinOperationHistory() {
        // 签名不是单据，归属 ID 是用户 ID，接入操作记录后本人能借此查询自己用户行的变更
        assertThat(provider).isNotInstanceOf(BizAccessProvider.class);
    }

    @Test
    void anonymousCallerCannotRead() {
        assertThat(provider.canRead(7L)).isFalse();
        assertThat(provider.canWrite(7L)).isFalse();
    }
}
