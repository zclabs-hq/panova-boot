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

package cn.zclabs.panova.modules.system.controller.vo.user;

import cn.zclabs.panova.common.filter.FilterViewType;
import cn.zclabs.panova.modules.system.application.dto.user.view.SysUserTableViewConfigDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * 当前用户可见的表格视图
 *
 * @param id            视图 ID
 * @param name          视图名称
 * @param viewType      视图类型
 * @param viewConfig    筛选与排序快照
 * @param defaultFlag   是否为默认视图
 * @param sort          视图展示顺序
 * @param version       乐观锁版本号
 * @param updatedAt     最近更新时间
 * @param compatible    是否与当前代码能力兼容
 * @param invalidReason 不兼容原因
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-20
 */
@Schema(title = "个人表格视图", description = "用户保存的表格视图，包含筛选、排序和展示设置。")
@Builder
public record SysUserTableViewVO(
    @Schema(title = "视图 ID", description = "用于标识视图的唯一编号。") Long id,
    @Schema(title = "视图名称", description = "用于展示和识别视图的名称。") String name,
    @Schema(title = "视图类型", description = "个人表格视图采用的类型。", example = "BASIC") FilterViewType viewType,
    @Schema(title = "筛选与排序快照", description = "保存个人视图时记录的筛选条件和排序规则快照。") SysUserTableViewConfigDTO viewConfig,
    @Schema(title = "默认视图标记", description = "默认视图标记：0 表示否，1 表示是。", example = "0") Integer defaultFlag,
    @Schema(title = "视图展示顺序", description = "控制个人视图的展示顺序，数值越小越靠前。", example = "0") Integer sort,
    @Schema(title = "乐观锁版本号", description = "当前记录的乐观锁版本号，用于识别并发修改。", example = "0") Integer version,
    @Schema(title = "最近更新时间", description = "当前记录最近一次更新的时间。") Instant updatedAt,
    @Schema(title = "兼容状态", description = "接口返回的是否与当前代码能力兼容。", example = "true") boolean compatible,
    @Schema(title = "不兼容原因", description = "个人视图无法继续使用时返回的具体原因。") String invalidReason) implements Serializable {

    @Serial
    private static final long serialVersionUID = 8729066075375932383L;

}
