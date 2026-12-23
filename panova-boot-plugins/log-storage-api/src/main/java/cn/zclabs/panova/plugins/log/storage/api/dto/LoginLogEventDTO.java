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

package cn.zclabs.panova.plugins.log.storage.api.dto;

import cn.zclabs.panova.plugins.log.storage.api.enums.LogLoginAction;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogResult;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogType;
import lombok.Builder;

import java.util.Map;

/**
 * 登录日志写事件，可投递缓冲后批量写
 *
 * @param header                 日志头
 * @param sessionId              会话 ID
 * @param userId                 用户 ID
 * @param account                账号
 * @param action                 登录动作，写入数据库时不能为空
 * @param result                 结果，写入数据库时不能为空
 * @param errorCode              错误码，可空
 * @param userAgent              浏览器标识
 * @param loginDevice            登录设备
 * @param impersonationSessionId 代入会话 ID
 * @param context                上下文，写入数据库时不能为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
@Builder(toBuilder = true)
public record LoginLogEventDTO(
    LogHeaderDTO header,
    Long sessionId,
    Long userId,
    String account,
    LogLoginAction action,
    LogResult result,
    String errorCode,
    String userAgent,
    String loginDevice,
    Long impersonationSessionId,
    Map<String, Object> context) implements LogEventDTO {

    /**
     * {@inheritDoc}
     *
     * @return {@link LogType} 登录日志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Override
    public LogType type() {
        return LogType.LOGIN;
    }

    /**
     * 替换日志头并返回新日志事件
     *
     * @param header 更新后的日志头
     * @return {@link LoginLogEventDTO} 新事件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Override
    public LoginLogEventDTO withHeader(LogHeaderDTO header) {
        return toBuilder()
            .header(header)
            .build();
    }
}
