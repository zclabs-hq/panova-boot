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

package cn.zclabs.panova.modules.log.controller.vo.operation;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.util.Map;

/**
 * 操作日志详情
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(title = "操作日志详情", description = "操作日志详情。")
public class LogOperationDetailVO extends LogOperationVO {

    @Serial
    private static final long serialVersionUID = 2682470254945148803L;

    /**
     * 代入时被代入成员的姓名，从 context 中取出；未代入或旧记录没有记下姓名时为空
     */
    @Schema(title = "代入成员", description = "代入时被代入成员的姓名，未代入时为空。")
    private String effectiveUserName;

    /**
     * 上下文 jsonb 原文
     */
    @Schema(title = "上下文", description = "上下文 jsonb 原文。")
    private String context;

    /**
     * 业务记录时保存的附加摘要，只在详情返回
     */
    @Schema(title = "操作附加数据", description = "附件类操作的文件清单，其他类型为空对象")
    private Map<String, Object> extra;

}
