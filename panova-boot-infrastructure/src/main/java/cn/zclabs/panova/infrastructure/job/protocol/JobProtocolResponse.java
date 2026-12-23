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

import cn.zclabs.panova.infrastructure.i18n.I18nUtils;

/**
 * 执行器与调度中心之间的响应，字段名和状态码遵循 XXL-JOB 3.5.0 协议
 *
 * @param code 协议状态码（200 成功，500 失败）
 * @param msg  提示或失败说明
 * @param data 响应数据载荷
 * @param <T>  载荷类型
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
public record JobProtocolResponse<T>(int code, String msg, T data) {

    /**
     * 协议成功码
     */
    public static final int CODE_SUCCESS = 200;

    /**
     * 协议失败码
     */
    public static final int CODE_FAILURE = 500;

    /**
     * 判断当前协议响应是否成功
     *
     * @return {@code boolean} 状态码为 {@link #CODE_SUCCESS} 时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public boolean isSuccess() {
        return code == CODE_SUCCESS;
    }

    /**
     * 构造无载荷的成功响应
     *
     * @param <T> 载荷类型
     * @return {@link JobProtocolResponse} 成功响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static <T> JobProtocolResponse<T> success() {
        return new JobProtocolResponse<>(CODE_SUCCESS, I18nUtils.getMessage("common.success"), null);
    }

    /**
     * 构造携带数据载荷的成功响应
     *
     * @param data 响应数据
     * @param <T>  载荷类型
     * @return {@link JobProtocolResponse} 成功响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static <T> JobProtocolResponse<T> success(T data) {
        return new JobProtocolResponse<>(CODE_SUCCESS, I18nUtils.getMessage("common.success"), data);
    }

    /**
     * 构造携带错误说明的失败响应
     *
     * @param msg 错误原因
     * @param <T> 载荷类型
     * @return {@link JobProtocolResponse} 失败响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static <T> JobProtocolResponse<T> fail(String msg) {
        return new JobProtocolResponse<>(CODE_FAILURE, msg, null);
    }
}
