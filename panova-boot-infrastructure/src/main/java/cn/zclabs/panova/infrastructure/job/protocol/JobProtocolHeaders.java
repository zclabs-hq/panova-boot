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

package cn.zclabs.panova.infrastructure.job.protocol;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 跨进程调度协议的请求头、注册分组、运行模式与阻塞策略常量
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class JobProtocolHeaders {

    /**
     * XXL-JOB 3.5.0 使用的通信令牌请求头
     */
    public static final String ACCESS_TOKEN = "XXL-JOB-ACCESS-TOKEN";

    /**
     * XXL-JOB 3.5.0 使用的执行器应用标识请求头
     */
    public static final String APP_NAME = "XXL-JOB-APPNAME";

    /**
     * 执行器注册类型常量
     */
    public static final String REGISTRY_GROUP_EXECUTOR = "EXECUTOR";

    /**
     * 主应用执行器支持的 BEAN 运行模式
     */
    public static final String GLUE_TYPE_BEAN = "BEAN";

    /**
     * 阻塞策略：单机串行
     */
    public static final String BLOCK_STRATEGY_SERIAL = "SERIAL_EXECUTION";

    /**
     * 阻塞策略：丢弃后续调度
     */
    public static final String BLOCK_STRATEGY_DISCARD_LATER = "DISCARD_LATER";

    /**
     * 阻塞策略：覆盖之前调度
     */
    public static final String BLOCK_STRATEGY_COVER_EARLY = "COVER_EARLY";
}
