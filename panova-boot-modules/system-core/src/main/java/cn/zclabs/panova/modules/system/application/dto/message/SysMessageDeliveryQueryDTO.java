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
 * 投递明细按接收人分页查询：一位接收人只要有一条投递符合渠道、状态和异常条件，就连同其他渠道一起返回
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Getter
@Setter
@Schema(title = "投递明细分页查询请求")
public class SysMessageDeliveryQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = 4127730985166210374L;

    /**
     * 接收人关键字
     */
    @Schema(title = "接收人关键字", description = "匹配接收人名称，以及内部用户的账号、姓名和昵称；输入完整邮箱或手机号时精确匹配外部地址")
    private String keyword;

    /**
     * 渠道
     */
    @Schema(title = "渠道", example = "EMAIL")
    private String channel;

    /**
     * 投递状态
     */
    @Schema(title = "投递状态", example = "FAILED")
    private String status;

    /**
     * 只看异常
     */
    @Schema(title = "只看异常", description = "为 true 时只返回有失败、结果未知或未发送投递的接收人")
    private Boolean abnormal;
}
