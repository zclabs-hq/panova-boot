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

package cn.zclabs.panova.modules.system.controller.vo.dashboard;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 个人工作台卡片布局视图
 *
 * @param workspaceType 工作区类型编码：1 表示平台后台，2 表示租户工作区
 * @param customized    用户是否已保存自定义布局
 * @param widgets       有序工作台卡片配置列表
 * @param version       乐观锁版本号，尚未建行时为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Builder
@Schema(title = "个人工作台布局", description = "当前用户在当前工作区下保存的工作台卡片顺序、显隐与宽度配置。")
public record SysUserDashboardLayoutVO(
    @Schema(title = "工作区类型", description = "1 表示平台后台，2 表示租户工作区。") Integer workspaceType,
    @Schema(title = "是否已自定义", description = "为 true 时采用已保存布局，为 false 时采用默认编排。") boolean customized,
    @Schema(title = "卡片列表", description = "按顺序排列的卡片配置项。") List<WidgetItem> widgets,
    @Schema(title = "版本号", description = "记录乐观锁版本号，尚未创建行时为空。") Integer version) implements Serializable {

    @Serial
    private static final long serialVersionUID = 8391047261958302417L;

    /**
     * 单张工作台卡片布局项
     *
     * @param widgetKey 卡片唯一标识
     * @param visible   是否展示
     * @param span      12 栏宽度档位（3 / 4 / 6 / 8 / 12）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Builder
    @Schema(name = "SysUserDashboardLayoutVO.WidgetItem", title = "工作台卡片布局项", description = "单张工作台卡片的标识、显隐与栅格宽度。")
    public record WidgetItem(
        @Schema(title = "卡片标识") String widgetKey,
        @Schema(title = "是否展示") boolean visible,
        @Schema(title = "栅格宽度") int span) implements Serializable {

        @Serial
        private static final long serialVersionUID = -4920173846291048273L;
    }
}
