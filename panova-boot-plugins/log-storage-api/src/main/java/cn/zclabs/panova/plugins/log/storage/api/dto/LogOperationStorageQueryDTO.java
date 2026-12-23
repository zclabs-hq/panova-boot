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

package cn.zclabs.panova.plugins.log.storage.api.dto;

import cn.zclabs.panova.common.core.PageQuery;

import java.io.Serial;
import java.io.Serializable;
import java.util.UUID;

/**
 * 操作日志查询，单号精确匹配，内容按文本匹配
 *
 * @param common   公共查询条件
 * @param page     分页条件
 * @param bizNo    业务单号
 * @param content  操作内容
 * @param apiLogId 关联接口日志 ID
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
public record LogOperationStorageQueryDTO(LogQueryFilterDTO common, PageQuery page,
                                          String bizNo, String content, UUID apiLogId) implements Serializable {

    @Serial
    private static final long serialVersionUID = 3282632535756837591L;

}
