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

package cn.zclabs.panova.plugins.log.storage.api;

import org.junit.jupiter.api.Test;

import java.net.HttpURLConnection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogResult;

/**
 * HTTP 状态纯分类：2xx/3xx 成功，4xx 拒绝，其余或空失败
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class LogResultTest {

    @Test
    void classifiesSuccessRejectedAndFailure() {
        assertEquals(LogResult.SUCCESS, LogResult.ofHttpStatus(HttpURLConnection.HTTP_OK));
        assertEquals(LogResult.SUCCESS, LogResult.ofHttpStatus(HttpURLConnection.HTTP_MOVED_PERM));
        assertEquals(LogResult.REJECTED, LogResult.ofHttpStatus(HttpURLConnection.HTTP_BAD_REQUEST));
        assertEquals(LogResult.REJECTED, LogResult.ofHttpStatus(HttpURLConnection.HTTP_NOT_FOUND));
        assertEquals(LogResult.FAILURE, LogResult.ofHttpStatus(HttpURLConnection.HTTP_INTERNAL_ERROR));
        assertEquals(LogResult.FAILURE, LogResult.ofHttpStatus(HttpURLConnection.HTTP_OK - 1));
        assertEquals(LogResult.FAILURE, LogResult.ofHttpStatus(null));
    }
}
