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

package cn.zclabs.panova.plugins.log.storage.api.enums;

import cn.zclabs.panova.common.enums.ContractEnum;

import java.net.HttpURLConnection;

/**
 * 日志结果；登录日志只用 SUCCESS / REJECTED / FAILURE，接口日志另有 UNKNOWN / CANCELLED
 * {@link #ofHttpStatus} 只按 HTTP 状态分类，不含业务码
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@ContractEnum(dict = true)
public enum LogResult {

    /**
     * 成功
     */
    SUCCESS,

    /**
     * 业务拒绝
     */
    REJECTED,

    /**
     * 失败
     */
    FAILURE,

    /**
     * 未知
     */
    UNKNOWN,

    /**
     * 取消
     */
    CANCELLED;

    /**
     * 按 HTTP 状态分类：2xx/3xx 成功，4xx 拒绝，其余或空失败
     *
     * @param httpStatus HTTP 状态，可为 {@code null}
     * @return {@link LogResult} 纯状态分类，不含异常优先或取消
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public static LogResult ofHttpStatus(Integer httpStatus) {
        if (httpStatus == null) {
            return FAILURE;
        }

        // 这里只根据 HTTP 状态分类，业务错误码和取消状态由日志采集方另外判断
        if (httpStatus >= HttpURLConnection.HTTP_OK && httpStatus < HttpURLConnection.HTTP_BAD_REQUEST) {
            return SUCCESS;
        }

        if (httpStatus >= HttpURLConnection.HTTP_BAD_REQUEST && httpStatus < HttpURLConnection.HTTP_INTERNAL_ERROR) {
            return REJECTED;
        }
        return FAILURE;
    }
}
