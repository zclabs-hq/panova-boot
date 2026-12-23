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

package cn.zclabs.panova.modules.system.application.dto.identity;

import cn.zclabs.panova.common.core.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 登录身份分页查询请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-07
 */
@Getter
@Setter
@Schema(title = "登录身份分页查询请求", description = "用于按条件分页查询登录身份列表。")
public class SysIdentityQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = 2686475356476909189L;

    /**
     * 用户ID
     */
    @Schema(title = "用户 ID", description = "用于标识用户的唯一编号。", example = "1888888888888888888")
    private Long userId;

    /**
     * 登录身份类型
     */
    @Schema(title = "登录身份类型", description = "查询时用于筛选登录身份类型。", example = "ACCOUNT")
    private String identityType;

    /**
     * 登录标识
     */
    @Schema(title = "登录标识", description = "查询时用于筛选登录标识。", example = "admin")
    private String identifier;

    /**
     * 身份状态：0-禁用 1-启用
     */
    @Schema(title = "身份状态", description = "身份状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;
}
