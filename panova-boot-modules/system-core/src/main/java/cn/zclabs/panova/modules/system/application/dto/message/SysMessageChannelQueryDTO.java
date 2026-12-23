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

package cn.zclabs.panova.modules.system.application.dto.message;

import cn.zclabs.panova.common.core.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 渠道账号分页查询请求
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@Getter
@Setter
@Schema(title = "渠道账号分页查询请求", description = "按名称、编码、渠道类型、驱动和状态筛选渠道账号。")
public class SysMessageChannelQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = 4302785519613508846L;

    /**
     * 名称或编码关键字
     */
    @Schema(title = "关键字", description = "同时匹配账号名称和账号编码。", example = "smtp")
    private String keyword;

    /**
     * 渠道类型
     */
    @Schema(title = "渠道类型", description = "EMAIL 或 SMS。", example = "EMAIL")
    private String channelType;

    /**
     * 驱动标识
     */
    @Schema(title = "驱动", description = "渠道驱动标识。", example = "smtp")
    private String provider;

    /**
     * 状态
     */
    @Schema(title = "状态", description = "0 表示停用，1 表示启用。", example = "1")
    private Integer status;
}
