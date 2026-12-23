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
 * 手动发送表单的下拉选项
 *
 * @param scene     手动发送场景
 * @param receivers 当前工作区的角色、组织、部门、岗位和有效成员
 * @param channels  渠道账号，含停用的
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Builder
@Schema(title = "手动发送选项")
public record SysMessageManualSendOptionsVO(
    @Schema(title = "手动发送场景") SysMessageSceneVO scene,
    @Schema(title = "接收人可选项") SysUserContextVO.Options receivers,
    @Schema(title = "渠道账号") List<SysMessageChannelOptionVO> channels) implements Serializable {

    @Serial
    private static final long serialVersionUID = 3264915820473159826L;
}
