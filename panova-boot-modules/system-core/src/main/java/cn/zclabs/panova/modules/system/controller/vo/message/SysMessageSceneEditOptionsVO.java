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

import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 场景配置表单的下拉选项
 *
 * @param channels  渠道账号，含停用的
 * @param receivers 当前工作区的角色、组织、部门、岗位和有效成员
 * @param templates 可关联的模板：租户为本租户和平台的模板，平台为平台模板
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Builder
@Schema(title = "场景配置选项")
public record SysMessageSceneEditOptionsVO(
    @Schema(title = "渠道账号") List<SysMessageChannelOptionVO> channels,
    @Schema(title = "接收人可选项") SysUserContextVO.Options receivers,
    @Schema(title = "可关联的模板") List<SysMessageTemplateOptionVO> templates) implements Serializable {

    @Serial
    private static final long serialVersionUID = -4718306259148730562L;
}
