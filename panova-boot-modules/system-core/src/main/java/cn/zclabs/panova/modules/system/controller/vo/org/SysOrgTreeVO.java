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

package cn.zclabs.panova.modules.system.controller.vo.org;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.util.ArrayList;
import java.util.List;

/**
 * 组织树节点响应对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@SuperBuilder
@Schema(title = "组织树节点", description = "构建组织树所需的节点信息。")
public class SysOrgTreeVO extends SysOrgVO {

    @Serial
    private static final long serialVersionUID = 4287368064876357925L;

    /**
     * 子节点列表
     */
    @Schema(title = "子节点列表", description = "当前节点直接包含的下级节点列表。")
    @Builder.Default
    private List<SysOrgTreeVO> children = new ArrayList<>();
}
