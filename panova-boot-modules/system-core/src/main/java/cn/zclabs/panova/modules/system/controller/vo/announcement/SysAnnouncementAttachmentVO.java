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

package cn.zclabs.panova.modules.system.controller.vo.announcement;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 公告附件
 *
 * @param id        文件 ID
 * @param name      原始文件名
 * @param mimeType  文件类型
 * @param sizeBytes 文件大小
 * @param available 文件是否仍可读取
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Schema(title = "公告附件")
public record SysAnnouncementAttachmentVO(
    @Schema(title = "文件 ID") Long id,
    @Schema(title = "原始文件名") String name,
    @Schema(title = "文件类型") String mimeType,
    @Schema(title = "文件大小") Long sizeBytes,
    @Schema(title = "是否可读取", description = "文件已删除或不属于公告所在工作区时为 false") boolean available
) implements Serializable {

    @Serial
    private static final long serialVersionUID = 4949791301570284755L;
}
