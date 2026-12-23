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

package cn.zclabs.panova.modules.system.application.dto.announcement;

import cn.zclabs.panova.common.core.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 阅读统计的人员筛选与分页；筛选只影响名单，不改变公告汇总人数
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
@Getter
@Setter
@Schema(title = "公告阅读人员查询请求")
public class SysAnnouncementReaderQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = 6493875201648327105L;

    /**
     * 姓名、账号或昵称关键字
     */
    @Schema(title = "人员关键字", description = "匹配姓名、账号、昵称或用户 ID")
    private String keyword;

    /**
     * 当前应读人员；false 为已离开范围，未传为全部
     */
    @Schema(title = "是否当前应读人员")
    private Boolean current;

    /**
     * 已读状态；未传时不限制
     */
    @Schema(title = "是否已读")
    private Boolean read;

    /**
     * 回执状态；仅适用于要求回执的公告，未传时不限制
     */
    @Schema(title = "是否已回执")
    private Boolean receipt;

    /**
     * 逾期状态；未传时不限制
     */
    @Schema(title = "是否逾期")
    private Boolean overdue;
}
