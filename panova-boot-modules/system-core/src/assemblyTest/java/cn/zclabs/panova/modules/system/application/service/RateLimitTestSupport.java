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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.capture.ApiPayloadCapturer;
import cn.zclabs.panova.infrastructure.log.exception.ExceptionLogRecorder;
import cn.zclabs.panova.infrastructure.ratelimit.RateLimitAspect;
import cn.zclabs.panova.infrastructure.security.token.TokenHasher;
import cn.zclabs.panova.infrastructure.web.mvc.GlobalExceptionHandler;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import java.util.function.Supplier;

import static org.mockito.Mockito.mock;

/**
 * 限流与事务切面集成测试共用夹具，装配代理容器、{@link MockMvc} 与标准限流键生成工具
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
final class RateLimitTestSupport {

    private RateLimitTestSupport() {
    }

    /**
     * 初始化 i18n 消息源、绑定租户工作区操作身份，并启动带限流与事务切面的 Spring 上下文
     *
     * @param redis           Redis 客户端替身
     * @param transactions    事务管理器替身
     * @param serviceType     被测业务服务类型
     * @param serviceSupplier 被测业务服务实例提供器
     * @param <T>             被测业务服务泛型
     * @return {@link AnnotationConfigApplicationContext} 已刷新的测试应用上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    static <T> AnnotationConfigApplicationContext startProxyContext(RedisClient redis,
                                                                  PlatformTransactionManager transactions,
                                                                  Class<T> serviceType,
                                                                  Supplier<T> serviceSupplier) {
        StaticMessageSource messageSource = new StaticMessageSource();
        messageSource.setUseCodeAsDefaultMessage(true);
        new I18nUtils(messageSource);

        UserContextHolder.set(UserContext.ofSystem().toBuilder().userId(7L)
            .session(UserContext.Session.workspace(2L)).build());

        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.register(ProxyConfiguration.class);
        context.registerBean(RateLimitAspect.class, () -> new RateLimitAspect(redis));
        context.registerBean(PlatformTransactionManager.class, () -> transactions);
        context.registerBean(serviceType, serviceSupplier);
        context.refresh();
        return context;
    }

    /**
     * 基于独立控制器和全局异常处理器构建 {@link MockMvc}
     *
     * @param exceptionLog 异常日志记录器替身
     * @param controllers  待挂载的控制器实例
     * @return {@link MockMvc} 独立测试客户端
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    static MockMvc buildMockMvc(ExceptionLogRecorder exceptionLog, Object... controllers) {
        return MockMvcBuilders.standaloneSetup(controllers)
            .setControllerAdvice(new GlobalExceptionHandler(exceptionLog, mock(ApiPayloadCapturer.class)))
            .build();
    }

    /**
     * 清理线程绑定用户上下文并关闭测试应用上下文
     *
     * @param context 待关闭的应用上下文，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    static void tearDown(AnnotationConfigApplicationContext context) {
        UserContextHolder.clear();
        if (context != null) {
            context.close();
        }
    }

    /**
     * 按线上 {@link RateLimitAspect} 规则计算限流 Redis 键
     *
     * @param value 原始限流维度值
     * @return {@link String} 哈希后的限流键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    static String rateKey(String value) {
        return "panova:rate-limit:" + TokenHasher.sha256Hex(value);
    }

    /**
     * 沿用 Spring 默认的事务顺序，由自动代理装配限流与事务切面
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Configuration(proxyBeanMethods = false)
    @EnableAspectJAutoProxy(proxyTargetClass = true)
    @EnableTransactionManagement(proxyTargetClass = true)
    static class ProxyConfiguration {
    }
}
