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

package cn.zclabs.panova.infrastructure.log.exception;

import cn.dev33.satoken.exception.NotLoginException;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogExceptionType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.redis.RedisConnectionFailureException;

import java.io.Serial;
import java.net.ConnectException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 异常分类、指纹与位置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-05
 */
class ExceptionClassifierTest {

    @Test
    void classifyKnownTypes() {
        assertEquals(LogExceptionType.AUTHENTICATION, ExceptionClassifier.typeOf(notLogin()));
        assertEquals(LogExceptionType.AUTHORIZATION, ExceptionClassifier.typeOf(BizException.of(ResultCode.FORBIDDEN)));
        assertEquals(LogExceptionType.BUSINESS, ExceptionClassifier.typeOf(BizException.of(ResultCode.BAD_REQUEST)));
        assertEquals(LogExceptionType.BUG, ExceptionClassifier.typeOf(new IllegalStateException("bad")));
        assertEquals(LogExceptionType.DEPENDENCY,
            ExceptionClassifier.typeOf(new RuntimeException(new ConnectException("down"))));
        assertEquals(LogExceptionType.DEPENDENCY,
            ExceptionClassifier.typeOf(new RedisConnectionFailureException("redis down")));
    }

    /**
     * 校验异常按继承链判定，自定义子类不能漏到 UNEXPECTED
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @Test
    void validationSubclassIsStillValidation() {
        assertEquals(LogExceptionType.VALIDATION, ExceptionClassifier.typeOf(new CustomBindException()));
    }

    @Test
    void illegalArgumentExceptionIsBugEvenWhenMessageContainsParameterWord() {
        assertEquals(LogExceptionType.BUG, ExceptionClassifier.typeOf(new IllegalArgumentException("参数不能为空")));
    }

    @Test
    void fingerprintIgnoresMessageAndIncludesDependencyPeer() {
        ExceptionClassifier.Classification first = ExceptionClassifier.classify(new IllegalStateException("one"), null);
        ExceptionClassifier.Classification second = ExceptionClassifier.classify(new IllegalStateException("two"), null);
        assertEquals(first.fingerprint(), second.fingerprint());

        ExceptionClassifier.Classification peerA =
            ExceptionClassifier.classify(new RuntimeException(new ConnectException("down")), "db-a");
        ExceptionClassifier.Classification peerB =
            ExceptionClassifier.classify(new RuntimeException(new ConnectException("down")), "db-b");
        assertNotEquals(peerA.fingerprint(), peerB.fingerprint());
    }

    /**
     * 只取应用栈帧并保持原顺序，首帧作为位置，内部类保留 $ 后缀；没有应用栈帧时位置取异常类名
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @Test
    void usesApplicationFramesForLocationAndFingerprint() {
        StackTraceElement framework = new StackTraceElement("org.springframework.Service", "invoke", "Service.java", 1);
        StackTraceElement first = new StackTraceElement("cn.zclabs.panova.Order$Line", "save", "Order.java", 21);
        StackTraceElement second = new StackTraceElement("cn.zclabs.panova.OrderService", "create", "OrderService.java", 35);
        IllegalStateException exception = new IllegalStateException();
        exception.setStackTrace(new StackTraceElement[]{framework, first, second});

        ExceptionClassifier.Classification classification = ExceptionClassifier.classify(exception, null);
        assertEquals("Order$Line.save:21", classification.location());
        assertEquals("java.lang.IllegalStateException||Order$Line.save,OrderService.create",
            classification.fingerprintInput());
        assertNull(classification.rootClass());

        exception.setStackTrace(new StackTraceElement[]{framework});
        assertEquals("java.lang.IllegalStateException", ExceptionClassifier.classify(exception, null).location());
    }

    /**
     * 业务异常跳过工厂方法所在的帧，位置、模块和指纹都取调用方；栈帧不在业务模块中时模块为 infrastructure
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @Test
    void businessExceptionSkipsFactoryFrames() {
        BizException exception = BizException.i18n("common.not-found");
        exception.setStackTrace(new StackTraceElement[]{
            new StackTraceElement(BizException.class.getName(), "i18n", "BizException.java", 126),
            new StackTraceElement(BizException.class.getName(), "i18n", "BizException.java", 111),
            new StackTraceElement("cn.zclabs.panova.modules.sales.application.service.SalesOrderService", "update",
                "SalesOrderService.java", 158),
            new StackTraceElement("cn.zclabs.panova.modules.sales.controller.SalesOrderController", "update",
                "SalesOrderController.java", 90)});

        ExceptionClassifier.Classification classification = ExceptionClassifier.classify(exception, null);

        assertEquals("SalesOrderService.update:158", classification.location());
        assertEquals("sales", classification.module());
        assertEquals("%s||SalesOrderService.update,SalesOrderController.update"
            .formatted(BizException.class.getName()), classification.fingerprintInput());
        assertEquals("infrastructure", ExceptionClassifier.moduleOf(
            List.of(new StackTraceElement("cn.zclabs.panova.infrastructure.web.HttpRequestUtils", "currentRequest", null, 1))));
    }

    /**
     * 认证和授权使用整个错误码区间，不能把某个具体枚举码当作区间起点
     *
     * @param code     业务错误码
     * @param expected 预期分类
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @ParameterizedTest
    @CsvSource({
        "40099, BUSINESS", "40100, AUTHENTICATION", "40199, AUTHENTICATION", "40200, BUSINESS",
        "40299, BUSINESS", "40300, AUTHORIZATION", "40399, AUTHORIZATION", "40400, BUSINESS"
    })
    void keepsAuthenticationAndAuthorizationRangeBoundaries(int code, LogExceptionType expected) {
        BizException exception = mock(BizException.class);
        when(exception.getCode()).thenReturn(code);
        assertEquals(expected, ExceptionClassifier.typeOf(exception));
    }

    private static NotLoginException notLogin() {
        return new NotLoginException("未提供令牌", "login", NotLoginException.NOT_TOKEN);
    }

    /**
     * BindException 子类，验证继承链匹配
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    private static final class CustomBindException extends org.springframework.validation.BindException {

            @Serial
        private static final long serialVersionUID = 6672838149202572945L;

        /**
         * 空目标对象，只用于分类
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-05
         */
        private CustomBindException() {
            super(new Object(), "target");
        }
    }
}
