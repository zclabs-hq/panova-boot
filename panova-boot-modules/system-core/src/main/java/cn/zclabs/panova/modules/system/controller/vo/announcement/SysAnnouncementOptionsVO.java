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

import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageSceneVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 公告编辑表单的下拉选项
 *
 * @param publishScene 公告发布场景
 * @param receivers    当前工作区的角色、组织、部门、岗位和有效成员
 * @param tenants      平台公告可投放的租户，租户工作区为空列表
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Builder
@Schema(title = "公告编辑选项")
public record SysAnnouncementOptionsVO(
    @Schema(title = "公告发布场景") SysMessageSceneVO publishScene,
    @Schema(title = "接收人可选项") SysUserContextVO.Options receivers,
    @Schema(title = "可投放的租户") List<SysAnnouncementTenantVO> tenants) implements Serializable {

    @Serial
    private static final long serialVersionUID = 6091847352618094735L;
}
