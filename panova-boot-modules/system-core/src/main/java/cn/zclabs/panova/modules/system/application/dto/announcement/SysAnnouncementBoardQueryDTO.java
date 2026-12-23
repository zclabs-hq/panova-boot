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
 * 我的公告分页查询
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Getter
@Setter
@Schema(title = "我的公告分页查询请求")
public class SysAnnouncementBoardQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = 2954716083354920175L;

    /**
     * 标题关键字
     */
    @Schema(title = "标题关键字")
    private String title;

    /**
     * 栏目
     */
    @Schema(title = "栏目")
    private String sectionCode;

    /**
     * 只看未读
     */
    @Schema(title = "只看未读")
    private Boolean unread;
}
