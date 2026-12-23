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

package cn.zclabs.panova.common.exception;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.enums.ResultCode;
import lombok.Getter;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.PropertyKey;

import java.io.Serial;
import java.util.Arrays;

/**
 * 业务异常，保存接口翻译所需的状态码、消息键和参数；异常消息使用键和参数供堆栈排查
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
@Getter
public class BizException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = -4731092836042038828L;

    /**
     * 业务状态码
     */
    private final int code;

    /**
     * 业务结果码枚举，便于调用方识别场景
     */
    private final ResultCode resultCode;

    /**
     * 供接口异常处理器读取本地化文案的消息键
     */
    private final String messageKey;

    /**
     * 消息格式化参数，保存时复制以免调用方修改
     */
    private final Object[] messageArgs;

    /**
     * 内部唯一构造入口；未传 messageKey 时沿用结果码上的默认文案 key
     *
     * @param resultCode  业务结果码
     * @param messageKey  自定义消息 key，可为空
     * @param messageArgs 消息格式化参数
     * @param cause       原始异常，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    private BizException(ResultCode resultCode, String messageKey, Object[] messageArgs, Throwable cause) {
        super(buildMessage(resultCode, messageKey, messageArgs), cause);
        this.code = resultCode.getCode();
        this.resultCode = resultCode;
        this.messageKey = messageKey;
        this.messageArgs = messageArgs == null ? new Object[0] : messageArgs.clone();
    }

    /**
     * 异常消息优先使用自定义键，参数单独附在键后，不在 common 层翻译文案
     *
     * @param resultCode  业务结果码
     * @param messageKey  自定义消息键，可为空
     * @param messageArgs 消息格式化参数
     * @return {@link String} 供日志和堆栈排查的消息键及参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    private static String buildMessage(ResultCode resultCode, String messageKey, Object[] messageArgs) {
        String key = StringUtils.defaultIfBlank(messageKey, resultCode.getMessageKey());
        return ArrayUtils.isEmpty(messageArgs)
            ? key : "%s%s%s".formatted(key, Chars.SPACE, Arrays.toString(messageArgs));
    }

    /**
     * 返回消息格式化参数的副本
     *
     * @return {@link Object} 数组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public Object[] getMessageArgs() {
        return messageArgs.clone();
    }

    /**
     * 按结果码构造业务异常，文案使用枚举上的 messageKey
     *
     * @param resultCode 业务结果码
     * @return {@link BizException} 业务异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static BizException of(ResultCode resultCode) {
        return new BizException(resultCode, null, new Object[0], null);
    }

    /**
     * 按消息 key 构造业务异常，业务码默认为参数错误
     *
     * @param messageKey  消息 key
     * @param messageArgs 消息格式化参数
     * @return {@link BizException} 业务异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static BizException i18n(@PropertyKey(resourceBundle = "i18n.messages") String messageKey, Object... messageArgs) {
        return i18n(ResultCode.BAD_REQUEST, messageKey, messageArgs);
    }

    /**
     * 按业务结果码和消息 key 构造业务异常
     *
     * @param resultCode  业务结果码
     * @param messageKey  消息 key
     * @param messageArgs 消息格式化参数
     * @return {@link BizException} 业务异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static BizException i18n(ResultCode resultCode,
                                    @PropertyKey(resourceBundle = "i18n.messages") String messageKey, Object... messageArgs) {
        return new BizException(resultCode, messageKey, messageArgs, null);
    }

    /**
     * 按业务结果码和消息 key 构造业务异常，并保留原始异常链
     *
     * @param resultCode  业务结果码
     * @param messageKey  消息 key
     * @param cause       原始异常
     * @param messageArgs 消息格式化参数
     * @return {@link BizException} 业务异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static BizException i18n(ResultCode resultCode, @PropertyKey(resourceBundle = "i18n.messages") String messageKey,
                                    Throwable cause, Object... messageArgs) {
        return new BizException(resultCode, messageKey, messageArgs, cause);
    }
}
