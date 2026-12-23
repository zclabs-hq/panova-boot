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

package cn.zclabs.panova.infrastructure.datascope;

import cn.zclabs.panova.common.context.DataScopeContextHolder;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

import java.io.Serial;

/**
 * 为 {@link DataScopeUnscoped} 代理调用临时关闭数据范围，结束后恢复，租户保持不变
 * 受检异常经内部包装后还原抛出
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Aspect
@Component
public class DataScopeUnscopedAspect {

    /**
     * 在 UNSCOPED 下执行目标方法，返回原结果并保留目标方法抛出的异常类型
     *
     * @param joinPoint 当前代理方法调用
     * @return {@link Object} 目标方法返回值，可为空
     * @throws Throwable 目标方法抛出的异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    @Around("@within(cn.zclabs.panova.infrastructure.datascope.DataScopeUnscoped)"
        + " || @annotation(cn.zclabs.panova.infrastructure.datascope.DataScopeUnscoped)")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        try {
            return DataScopeContextHolder.callUnscoped(() -> {
                try {
                    return joinPoint.proceed();
                } catch (RuntimeException | Error exception) {
                    throw exception;
                } catch (Throwable exception) {
                    throw new CheckedFailure(exception);
                }
            });
        } catch (CheckedFailure exception) {
            throw exception.getCause();
        }
    }

    /**
     * 在 Supplier 中暂存受检异常，切面最外层捕获后重新抛出原异常
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private static final class CheckedFailure extends RuntimeException {

        /**
         * 异常序列化版本
         */
        @Serial
        private static final long serialVersionUID = 7597561659371026390L;

        /**
         * 包装目标方法抛出的受检异常
         *
         * @param cause 原异常
         * @author payne.zhuang
         * @since 1.0.0 - 2026-02-21
         */
        private CheckedFailure(Throwable cause) {
            super(cause);
        }
    }
}
