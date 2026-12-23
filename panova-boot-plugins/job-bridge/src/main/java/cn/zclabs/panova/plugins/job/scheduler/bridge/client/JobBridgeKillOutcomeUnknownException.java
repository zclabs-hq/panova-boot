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

package cn.zclabs.panova.plugins.job.scheduler.bridge.client;

import java.io.Serial;

/**
 * 终止任务执行请求的结果尚无法确认时抛出的异常，用于记录待确认审计并提示用户核查
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public class JobBridgeKillOutcomeUnknownException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 7893250036400874756L;

    /**
     * 按原因说明构造异常
     *
     * @param message 错误说明
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public JobBridgeKillOutcomeUnknownException(String message) {
        super(message);
    }

    /**
     * 按底层通信异常构造异常
     *
     * @param message 错误说明
     * @param cause   底层异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public JobBridgeKillOutcomeUnknownException(String message, Throwable cause) {
        super(message, cause);
    }
}
