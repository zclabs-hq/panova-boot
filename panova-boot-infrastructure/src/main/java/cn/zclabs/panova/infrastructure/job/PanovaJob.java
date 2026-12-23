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

import java.lang.annotation.*;

/**
 * 声明可被调度中心触发执行的任务处理器方法
 * <p>
 * 标注在无参 Spring Bean 方法上，运行期通过 {@link PanovaJobContext} 读取触发参数与写入执行日志
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@Inherited
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface PanovaJob {

    /**
     * 任务处理器名称，与调度中心配置的 ExecutorHandler 保持一致
     *
     * @return {@link String} 处理器名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    String value();

    /**
     * 处理器初始化方法名称，位于同一 Bean 内且无参数，留空表示无需初始化钩子
     *
     * @return {@link String} 初始化方法名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    String init() default "";

    /**
     * 处理器销毁方法名称，位于同一 Bean 内且无参数，留空表示无需销毁钩子
     *
     * @return {@link String} 销毁方法名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    String destroy() default "";
}
