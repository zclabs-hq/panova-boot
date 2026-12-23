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

package cn.zclabs.panova.common.core;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标在可替换的插件接口上，任一实现装配成功即可向前端公布同一能力
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface PluginCapability {

    /**
     * 与实现名称无关的能力标识
     *
     * @return {@link String} 前端依赖的标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    String value();
}
