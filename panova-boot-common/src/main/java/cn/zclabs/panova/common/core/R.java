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

import cn.zclabs.panova.common.enums.ResultCode;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 统一响应对象（record），封装接口返回的状态码、消息、成功标记与业务数据
 *
 * @param code    业务状态码
 * @param data    响应数据
 * @param message 响应消息
 * @param success 请求是否成功
 * @param <T>     数据泛型
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonPropertyOrder({"code", "data", "message", "success"})
public record R<T>(@Schema(title = "业务状态码", description = "用于判断接口处理结果的业务状态码。") int code,
                   @Schema(title = "响应数据", description = "接口处理成功后返回的业务数据。") T data,
                   @Schema(title = "响应消息", description = "接口返回的结果说明或错误提示。") String message,
                   @Schema(title = "请求是否成功", description = "接口请求是否已成功处理。") boolean success) {

    // ==================== 成功 ====================

    /**
     * 构造成功响应（无数据）
     *
     * @param <T> 数据泛型
     * @return {@link R} 成功响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static <T> R<T> ok() {
        return new R<>(ResultCode.SUCCESS.getCode(), null, "success", true);
    }

    /**
     * 构造成功响应（带数据）
     *
     * @param data 响应数据
     * @param <T>  数据泛型
     * @return {@link R} 成功响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static <T> R<T> ok(T data) {
        return new R<>(ResultCode.SUCCESS.getCode(), data, "success", true);
    }

    /**
     * 构造成功响应（自定义消息 + 数据）
     *
     * @param message 响应消息
     * @param data    响应数据
     * @param <T>     数据泛型
     * @return {@link R} 成功响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static <T> R<T> ok(String message, T data) {
        return new R<>(ResultCode.SUCCESS.getCode(), data, message, true);
    }

    // ==================== 失败 ====================

    /**
     * 构造失败响应（默认失败码）
     *
     * @param message 错误消息
     * @param <T>     数据泛型
     * @return {@link R} 失败响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static <T> R<T> fail(String message) {
        return fail(ResultCode.BAD_REQUEST, message);
    }

    /**
     * 构造失败响应（枚举 + 提示）；common 不读取国际化资源，提示由调用方按 messageKey 翻译后传入
     *
     * @param resultCode 业务结果码
     * @param message    当前语言的错误消息
     * @param <T>        数据泛型
     * @return {@link R} 失败响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static <T> R<T> fail(ResultCode resultCode, String message) {
        return new R<>(resultCode.getCode(), null, message, false);
    }

    /**
     * 构造失败响应（自定义状态码）
     *
     * @param code    业务状态码
     * @param message 错误消息
     * @param <T>     数据泛型
     * @return {@link R} 失败响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static <T> R<T> fail(int code, String message) {
        return new R<>(code, null, message, false);
    }

    /**
     * 构造失败响应（自定义状态码 + 数据）
     *
     * @param code    业务状态码
     * @param message 错误消息
     * @param data    响应数据
     * @param <T>     数据泛型
     * @return {@link R} 失败响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static <T> R<T> fail(int code, String message, T data) {
        return new R<>(code, data, message, false);
    }
}
