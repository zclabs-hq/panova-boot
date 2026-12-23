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

package cn.zclabs.panova.modules.log.controller.vo.exception;

import cn.zclabs.panova.modules.log.controller.vo.LogRecordVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 异常日志
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(title = "异常日志", description = "异常日志。")
public class LogExceptionVO extends LogRecordVO {

    @Serial
    private static final long serialVersionUID = -669794070582492576L;

    /**
     * 模块
     */
    @Schema(title = "模块", description = "权限码第一段或 infrastructure。")
    private String module;

    /**
     * 异常类型
     */
    @Schema(title = "异常类型", description = "DEPENDENCY / BUG / BUSINESS 等。")
    private String exceptionType;

    /**
     * 错误码
     */
    @Schema(title = "错误码", description = "错误码。")
    private String errorCode;

    /**
     * 异常类
     */
    @Schema(title = "异常类", description = "异常类全名。")
    private String exceptionClass;

    /**
     * 根因类
     */
    @Schema(title = "根因类", description = "根因异常类全名。")
    private String rootClass;

    /**
     * 消息
     */
    @Schema(title = "消息", description = "脱敏后的异常消息。")
    private String message;

    /**
     * 指纹
     */
    @Schema(title = "指纹", description = "问题指纹。")
    private String fingerprint;

    /**
     * 来源 IP
     */
    @Schema(title = "来源 IP", description = "客户端 IP。")
    private String clientIp;

    /**
     * IP 归属地
     */
    @Schema(title = "IP 归属地", description = "来源 IP 归属地。")
    private String clientRegion;

}
