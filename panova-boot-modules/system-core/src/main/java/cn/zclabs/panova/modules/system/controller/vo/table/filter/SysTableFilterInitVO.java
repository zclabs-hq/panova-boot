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

package cn.zclabs.panova.modules.system.controller.vo.table.filter;

import cn.zclabs.panova.modules.system.controller.vo.user.SysUserTableViewVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 筛选字段和个人视图
 *
 * @param fields 当前开放的筛选字段
 * @param views  当前用户保存的视图
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Builder
@Schema(title = "筛选字段和个人视图", description = "表格初始化所需的筛选字段和个人视图。")
public record SysTableFilterInitVO(
    @Schema(title = "当前开放字段", description = "当前表格已经开放并可用于筛选的字段列表。") List<SysTableFilterInitFieldVO> fields,
    @Schema(title = "当前用户保存的视图", description = "当前用户为该表格保存的个人视图列表。") List<SysUserTableViewVO> views) implements Serializable {

    @Serial
    private static final long serialVersionUID = -8288789824619801407L;

}
