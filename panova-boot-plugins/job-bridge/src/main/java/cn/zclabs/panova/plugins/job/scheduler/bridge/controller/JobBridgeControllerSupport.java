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

package cn.zclabs.panova.plugins.job.scheduler.bridge.controller;

import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.plugins.job.scheduler.bridge.client.JobBridgeRemoteException;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.http.ResponseEntity;

import java.util.function.Supplier;

/**
 * 桥接控制器共用的调用入口，按 {@link JobBridgeRemoteException} 中的状态、业务码和提示返回错误
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class JobBridgeControllerSupport {

    /**
     * 调用调度服务，发生业务错误时保留其 HTTP 状态、业务码和提示
     *
     * @param action 返回 {@link R} 的代理执行逻辑
     * @param <T>    响应数据泛型
     * @return {@link ResponseEntity} 统一响应体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    static <T> ResponseEntity<R<T>> execute(Supplier<R<T>> action) {
        try {
            return ResponseEntity.ok(action.get());
        } catch (JobBridgeRemoteException ex) {
            return ResponseEntity.status(ex.getStatus())
                .body(R.fail(ex.getCode(), ex.getRemoteMessage()));
        }
    }
}
