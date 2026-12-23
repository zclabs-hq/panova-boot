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

package cn.zclabs.panova.infrastructure.job;

import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 {@link PanovaJobRegistry} 的注解扫描、签名校验、重名检测、包前缀排除及生命周期钩子
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
class PanovaJobRegistryTest {

    @Test
    void scansHandlersWithLifecycleHooksAndSkipsExcludedPackages() throws Throwable {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.register(ValidJobBean.class);
            context.refresh();

            PanovaJobRegistry registry = new PanovaJobRegistry();
            registry.scan(context, "org.springframework.,spring.");

            assertThat(registry.handlerNames()).containsExactly("sampleJob");
            var handler = registry.find("sampleJob");
            assertThat(handler).isNotNull();
            handler.invokeInit();
            handler.invokeExecute();
            handler.invokeDestroy();

            ValidJobBean bean = context.getBean(ValidJobBean.class);
            assertThat(bean.events).containsExactly("init", "execute", "destroy");

            registry.scan(context, ValidJobBean.class.getName());
        }

        try (var context = new AnnotationConfigApplicationContext()) {
            context.register(ValidJobBean.class);
            context.refresh();
            PanovaJobRegistry filteredRegistry = new PanovaJobRegistry();
            filteredRegistry.scan(context, "cn.zclabs.panova.infrastructure.job.");
            assertThat(filteredRegistry.handlerNames()).isEmpty();
        }
    }

    @Test
    void rejectsBlankNameParametersDuplicatesAndInvalidLifecycleHooks() {
        assertScanFailure(BlankNameBean.class, "处理器名称不能为空");
        assertScanFailure(ParameterizedMethodBean.class, "不能声明参数");
        assertScanFailure(DuplicateNameBean.class, "重复的 @PanovaJob 处理器名称");
        assertScanFailure(MissingLifecycleBean.class, "init 方法不存在");
    }

    private static void assertScanFailure(Class<?> beanType, String messagePart) {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.register(beanType);
            context.refresh();
            PanovaJobRegistry registry = new PanovaJobRegistry();
            assertThatThrownBy(() -> registry.scan(context, "org.springframework."))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(messagePart);
        }
    }

    /**
     * 含初始化和销毁钩子的合法处理器夹具
     *
     * @since 1.0.0 - 2026-07-05
     */
    static class ValidJobBean {

        /**
         * 生命周期调用顺序记录
         */
        final List<String> events = new ArrayList<>();

        @PanovaJob(value = "sampleJob", init = "onInit", destroy = "onDestroy")
        void run() {
            events.add("execute");
        }

        void onInit() {
            events.add("init");
        }

        void onDestroy() {
            events.add("destroy");
        }
    }

    /**
     * 空白处理器名称夹具
     *
     * @since 1.0.0 - 2026-07-05
     */
    static class BlankNameBean {

        @PanovaJob(" ")
        void run() {
            // 验证空白处理器名称被扫描阶段拒绝
        }
    }

    /**
     * 带参处理器方法夹具
     *
     * @since 1.0.0 - 2026-07-05
     */
    static class ParameterizedMethodBean {

        @PanovaJob("paramJob")
        void run(String illegalParam) {
            // 验证带参方法被扫描阶段拒绝
        }
    }

    /**
     * 重复处理器名称夹具
     *
     * @since 1.0.0 - 2026-07-05
     */
    static class DuplicateNameBean {

        @PanovaJob("dupJob")
        void first() {
            // 首个声明
        }

        @PanovaJob("dupJob")
        void second() {
            // 重名声明
        }
    }

    /**
     * 声明不存在生命周期钩子的夹具
     *
     * @since 1.0.0 - 2026-07-05
     */
    static class MissingLifecycleBean {

        @PanovaJob(value = "badInitJob", init = "notExists")
        void run() {
            // 验证缺失 init 方法被拒绝
        }
    }
}
