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

package cn.zclabs.panova.modules.log.application.dto.login;

import cn.zclabs.panova.modules.log.application.dto.LogQueryDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 登录日志查询条件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
@Getter
@Setter
@Schema(title = "登录日志查询条件", description = "登录日志查询条件。")
public class LogLoginQueryDTO extends LogQueryDTO {

    @Serial
    private static final long serialVersionUID = -7175361536607473634L;

    /**
     * 账号，右模糊
     */
    @Schema(title = "账号", description = "按 account 右模糊匹配。", example = "zhang")
    private String account;

    /**
     * 登录动作
     */
    @Schema(title = "登录动作", description = "按登录、刷新令牌等动作精确筛选。", example = "LOGIN")
    private String action;

    /**
     * 结果
     */
    @Schema(title = "结果", description = "按 result 精确匹配。", example = "SUCCESS")
    private String result;

}
