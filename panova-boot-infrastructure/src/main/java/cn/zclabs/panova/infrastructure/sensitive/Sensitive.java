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

package cn.zclabs.panova.infrastructure.sensitive;


import java.lang.annotation.*;

/**
 * 为 String 字段声明脱敏类型，安装 SensitiveSerializerModifier 的 Jackson 序列化器按授权策略输出
 * <p>
 * 不限制字段所属类型为 VO，也不修改对象或数据库中的原值，非 String 属性上的注解会被跳过并记录日志
 * 是否输出原值由 UnmaskAuthorizer 决定，注解自身不进行权限判断
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Documented
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Sensitive {

    /**
     * 敏感字段类型，决定使用的掩码模板
     *
     * @return {@link SensitiveType} 脱敏类型
     */
    SensitiveType type();
}
