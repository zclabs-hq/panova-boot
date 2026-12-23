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

package cn.zclabs.panova.modules.system.controller.vo.recyclebin;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;

/**
 * 回收站可选业务类型展示项
 *
 * @param bizType 业务类型编码
 * @param label   当前语言下的业务类型展示名称
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Builder
@Schema(title = "回收站业务类型选项", description = "当前工作区已装配的回收站业务类型。")
public record SysRecycleBinTypeVO(
    String bizType,
    String label
) implements Serializable {

    @Serial
    private static final long serialVersionUID = -3948172650491827365L;
}
