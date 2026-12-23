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

package cn.zclabs.panova.modules.system.controller.vo.message;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 场景的可用模板中不满足当前场景要求的一份，通常是场景定义改了变量或渠道后模板没有跟着改
 *
 * @param templateCode 模板编码
 * @param reason       不满足的原因
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Schema(title = "不兼容的模板")
public record SysMessageSceneTemplateIssueVO(
    @Schema(title = "模板编码", example = "job.task.failed") String templateCode,
    @Schema(title = "原因") String reason) implements Serializable {

    @Serial
    private static final long serialVersionUID = -7560620956449703351L;

}
