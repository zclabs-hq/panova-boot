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

import cn.zclabs.panova.modules.log.controller.vo.LogRecordVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.util.UUID;

/**
 * 操作日志
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Schema(title = "操作日志", description = "操作日志。")
public class LogOperationVO extends LogRecordVO {

    @Serial
    private static final long serialVersionUID = 6727956978151819746L;

    /**
     * 业务对象 ID
     */
    @Schema(title = "业务对象 ID", description = "业务对象 ID")
    private String bizId;

    /**
     * 业务单号
     */
    @Schema(title = "业务单号", description = "业务单号")
    private String bizNo;

    /**
     * 操作类型编码
     */
    @Schema(title = "操作类型", description = "创建、修改、删除、附件操作或其他业务动作")
    private String operationType;

    /**
     * 操作内容
     */
    @Schema(title = "操作内容", description = "操作内容")
    private String content;

    /**
     * 操作原因或意见
     */
    @Schema(title = "操作原因或意见", description = "操作原因或意见")
    private String reason;

    /**
     * 关联的入站接口日志 ID
     */
    @Schema(title = "关联的入站接口日志 ID", description = "关联的入站接口日志 ID")
    private UUID apiLogId;

}
