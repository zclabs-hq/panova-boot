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

package cn.zclabs.panova.plugins.message.channel.api.support;

import cn.zclabs.panova.plugins.message.channel.api.dto.MessageSendResultDTO;
import lombok.extern.slf4j.Slf4j;

/**
 * 即时通讯渠道把平台错误码和 HTTP 状态归类为投递结果的共用规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Slf4j
public final class ImSendResults {

    /**
     * 限流状态码，与 5xx 一样按可重试处理
     */
    private static final int TOO_MANY_REQUESTS = 429;

    /**
     * 服务端错误起始状态码
     */
    private static final int SERVER_ERROR = 500;

    private ImSendResults() {
    }

    /**
     * 按平台业务错误码归类，可重试的错误码由各平台自行判断
     *
     * @param retryable 平台错误码是否属于可重试范围
     * @param code      平台错误码
     * @param reason    已脱敏的错误说明
     * @return {@link MessageSendResultDTO} 投递结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static MessageSendResultDTO ofPlatformError(boolean retryable, String code, String reason) {
        log.debug("平台拒绝消息, code={}, reason={}", code, reason);
        return retryable
            ? MessageSendResultDTO.retryable("message.send.im.refused", code)
            : MessageSendResultDTO.failed("message.send.im.refused", code);
    }

    /**
     * 按 HTTP 状态归类，5xx 与 429 可重试，其余不可重试
     *
     * @param status HTTP 状态码
     * @param reason 已脱敏的错误说明
     * @return {@link MessageSendResultDTO} 投递结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static MessageSendResultDTO ofHttpStatus(int status, String reason) {
        log.debug("平台请求失败, status={}, reason={}", status, reason);
        String code = String.valueOf(status);
        return isRetryableStatus(status)
            ? MessageSendResultDTO.retryable("message.send.im.server", code)
            : MessageSendResultDTO.failed("message.send.im.server", code);
    }

    /**
     * 判断 HTTP 状态是否值得重试
     *
     * @param status HTTP 状态码
     * @return {@code boolean} 5xx 或 429 时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static boolean isRetryableStatus(int status) {
        return status >= SERVER_ERROR || status == TOO_MANY_REQUESTS;
    }
}
