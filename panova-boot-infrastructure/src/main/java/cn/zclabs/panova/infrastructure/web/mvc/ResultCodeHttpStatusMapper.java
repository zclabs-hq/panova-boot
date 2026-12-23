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

package cn.zclabs.panova.infrastructure.web.mvc;

import cn.zclabs.panova.common.enums.ResultCode;
import org.springframework.http.HttpStatus;

/**
 * 业务结果码到 HTTP 状态的映射；业务码本身不依赖 Web 框架
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
public final class ResultCodeHttpStatusMapper {

    private ResultCodeHttpStatusMapper() {
    }

    /**
     * 按结果码枚举映射 HTTP 状态
     *
     * @param resultCode 结果码
     * @return {@link HttpStatus} HTTP 状态码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static HttpStatus toHttpStatus(ResultCode resultCode) {
        return toHttpStatus(resultCode.getCode());
    }

    /**
     * 按成功码、401/403 段、未找到码、限流和连接超限码、依赖不可用码和服务端错误区间映射状态，其余结果码返回 400
     *
     * @param businessCode 业务结果码
     * @return {@link HttpStatus} HTTP 状态码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static HttpStatus toHttpStatus(int businessCode) {
        if (businessCode == ResultCode.SUCCESS.getCode()) {
            return HttpStatus.OK;
        }
        if (ResultCode.isUnauthorizedCode(businessCode)) {
            return HttpStatus.UNAUTHORIZED;
        }
        if (ResultCode.isForbiddenCode(businessCode)) {
            return HttpStatus.FORBIDDEN;
        }
        if (businessCode == ResultCode.NOT_FOUND.getCode()) {
            return HttpStatus.NOT_FOUND;
        }
        if (businessCode == ResultCode.SSE_CONNECTION_LIMIT.getCode()
            || businessCode == ResultCode.RATE_LIMIT_EXCEEDED.getCode()) {
            return HttpStatus.TOO_MANY_REQUESTS;
        }
        if (businessCode == ResultCode.SERVICE_UNAVAILABLE.getCode()) {
            return HttpStatus.SERVICE_UNAVAILABLE;
        }
        if (businessCode >= ResultCode.INTERNAL_ERROR.getCode()) {
            return HttpStatus.INTERNAL_SERVER_ERROR;
        }
        return HttpStatus.BAD_REQUEST;
    }
}
