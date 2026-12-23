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

package cn.zclabs.panova.infrastructure.fieldpermission;

import java.lang.annotation.*;

/**
 * 声明参与字段级权限管控的资源对象，标注在响应 VO 类上
 * <p>
 * 启动时由 {@link FieldPermissionRegistry} 扫描收集，序列化时由 {@link FieldPermissionSerializerModifier} 识别
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface FieldPermissionResource {

    /**
     * 资源稳定编码，与数据资源编码保持一致（如 {@code sales.order}）
     *
     * @return {@link String} 资源编码
     */
    String resourceCode();

    /**
     * 资源展示名称的国际化键（如 {@code data-resource.sales.order}）
     *
     * @return {@link String} 国际化消息键
     */
    String labelKey();

    /**
     * 关联的高级筛选表标识（如 {@code sales.order}），未配置时为空字符串
     *
     * @return {@link String} 高级筛选表标识
     */
    String tableKey() default "";
}
