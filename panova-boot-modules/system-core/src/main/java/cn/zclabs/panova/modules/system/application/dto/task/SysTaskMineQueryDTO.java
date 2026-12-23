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

package cn.zclabs.panova.modules.system.application.dto.task;

import cn.zclabs.panova.common.core.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.time.Instant;
import java.util.List;

/**
 * 我的后台任务分页查询参数
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Getter
@Setter
@Schema(name = "SysTaskMineQueryDTO", description = "我的后台任务查询条件")
public class SysTaskMineQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = 4938172645091827365L;

    /**
     * 任务分类
     */
    @Schema(title = "任务分类", description = "支持 ALL、IMPORT、DOCUMENT、DATASET 和 ATTACHMENT，留空或传 ALL 时查询全部分类。")
    @Pattern(regexp = "(ALL|IMPORT|DOCUMENT|DATASET|ATTACHMENT)?", message = "{task.validation.category.invalid}")
    private String category;

    /**
     * 任务状态
     */
    @Schema(title = "任务状态", description = "PENDING、RUNNING、SUCCEEDED、FAILED、CANCELLED、EXPIRED。")
    @Pattern(regexp = "(PENDING|RUNNING|SUCCEEDED|FAILED|CANCELLED|EXPIRED)?", message = "{task.validation.status.invalid}")
    private String status;

    /**
     * 关键词
     */
    @Schema(title = "关键词", description = "匹配单号、文件名、模板、备注或结果摘要。")
    private String keyword;

    /**
     * 是否包含历史记录
     */
    @Schema(title = "包含历史记录", description = "设为 false 时，查询全部进行中的任务和显示期限内创建的已结束任务。设为 true 时，不受面板显示天数限制。")
    private boolean includeHistory;

    /**
     * 按 created_at 过滤的半开时间范围，[开始, 结束)
     */
    @Schema(title = "创建时间范围", description = "[开始, 结束)，按任务创建时间筛选，最多两项。")
    private List<Instant> createdAt;
}
