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
 * 发送记录分页查询
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Getter
@Setter
@Schema(title = "发送记录分页查询请求", description = "发送记录的分页与筛选条件，租户身份仅能查询当前租户")
public class SysMessageQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = 2861153746620903175L;

    /**
     * 具体内容标题，模糊匹配
     */
    @Schema(title = "标题", description = "按列表显示的公告或消息标题模糊匹配")
    private String title;

    /**
     * 场景编码
     */
    @Schema(title = "场景编码", description = "按消息场景编码精确匹配", example = "system.manual")
    private String sceneCode;

    /**
     * 来源
     */
    @Schema(title = "来源", description = "BUSINESS 业务事件，MANUAL 手动发送，ANNOUNCEMENT 公告", example = "MANUAL")
    private String sourceType;

    /**
     * 状态
     */
    @Schema(title = "状态", description = "按消息状态编码精确匹配，如 COMPLETED 表示处理完成", example = "COMPLETED")
    private String status;

    /**
     * 业务键，模糊匹配
     */
    @Schema(title = "业务键", description = "模糊匹配")
    private String bizKey;
    /**
     * 查询范围，平台 1、租户 2、全部 3；租户身份固定本租户
     */
    @Schema(title = "查询工作区", description = "1 表示平台，2 表示指定租户，3 表示全部；平台默认查平台，租户身份固定查当前租户")
    private Integer workspace;

    /**
     * 指定租户，仅平台查询时可选
     */
    @Schema(title = "所属租户", description = "平台查询指定租户时必填，需具有租户查询权限；租户身份仅允许传入当前租户 ID")
    private Long tenantId;

}
