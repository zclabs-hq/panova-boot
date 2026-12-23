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
 * 公告新建或修改成功后的标识与乐观锁版本
 *
 * @param id      公告 ID
 * @param version 最新乐观锁版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Schema(title = "公告保存结果")
public record SysAnnouncementSaveResultVO(
    @Schema(title = "公告 ID") Long id,
    @Schema(title = "最新版本号") Integer version) implements Serializable {

    @Serial
    private static final long serialVersionUID = 5820193746102938475L;
}
