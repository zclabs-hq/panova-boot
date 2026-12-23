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

import lombok.Getter;
import org.springframework.http.HttpStatusCode;

import java.io.Serial;

/**
 * 独立调度端 {@code panova-job-server} 返回业务错误或拒绝响应时抛出的桥接异常，保存远端的 HTTP 状态、业务错误码和提示
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Getter
public class JobBridgeRemoteException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = -1218013786724528908L;

    /**
     * 远端返回的 HTTP 状态码
     */
    private final HttpStatusCode status;

    /**
     * 远端返回的统一业务状态码
     */
    private final int code;

    /**
     * 远端返回的本地化错误说明
     */
    private final String remoteMessage;

    /**
     * 保存调度服务返回的错误
     *
     * @param status        HTTP 状态码
     * @param code          业务状态码
     * @param remoteMessage 错误说明
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    public JobBridgeRemoteException(HttpStatusCode status, int code, String remoteMessage) {
        super(remoteMessage);
        this.status = status;
        this.code = code;
        this.remoteMessage = remoteMessage;
    }
}
