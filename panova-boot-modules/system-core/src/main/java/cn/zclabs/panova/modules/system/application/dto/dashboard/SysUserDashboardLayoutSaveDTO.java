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

package cn.zclabs.panova.modules.system.application.dto.dashboard;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 保存个人工作台布局请求参数
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Getter
@Setter
@Schema(title = "保存工作台布局请求", description = "按当前工作区保存个人工作台卡片顺序、显隐与栅格宽度。")
public class SysUserDashboardLayoutSaveDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 6429183746501928374L;

    /**
     * 工作区类型编码：1 表示平台后台，2 表示租户工作区
     */
    @NotNull(message = "{system.dashboard.layout.validation.workspace-type.required}")
    @Schema(title = "工作区类型", description = "1 表示平台后台，2 表示租户工作区，须与当前会话一致。", example = "2")
    private Integer workspaceType;

    /**
     * 有序工作台卡片列表
     */
    @NotNull(message = "{system.dashboard.layout.validation.widgets.required}")
    @Size(max = 64, message = "{system.dashboard.layout.validation.widgets.size}")
    @Schema(title = "工作台卡片列表", description = "按展示顺序排列的工作台卡片配置数组。")
    private List<@Valid @NotNull(message = "{system.dashboard.layout.validation.widget.required}") WidgetItem> widgets;

    /**
     * 乐观锁版本号：首次创建传 {@code null}，修改已有行传非负整数
     */
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号", description = "首次保存传 null，修改已有配置时回传查询得到的版本号。", example = "0", nullable = true)
    private Integer version;

    /**
     * 单张工作台卡片的布局配置项
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Getter
    @Setter
    @Schema(name = "SysUserDashboardLayoutSaveDTO.WidgetItem", title = "工作台卡片布局项", description = "单张卡片的标识、可见性与 12 栏宽度。")
    public static class WidgetItem implements Serializable {

        @Serial
        private static final long serialVersionUID = -5182736491028374651L;

        /**
         * 卡片唯一标识
         */
        @NotBlank(message = "{system.dashboard.layout.validation.widget-key.required}")
        @Size(max = 128, message = "{system.dashboard.layout.validation.widget-key.size}")
        @Schema(title = "卡片标识", description = "工作台卡片的唯一注册标识。", example = "system.platform-metrics")
        private String widgetKey;

        /**
         * 是否在工作台展示
         */
        @Schema(title = "是否展示", description = "为 true 时在工作台显示，为 false 时隐藏。", example = "true")
        private boolean visible;

        /**
         * 12 栏栅格宽度档位（3 / 4 / 6 / 8 / 12）
         */
        @NotNull(message = "{system.dashboard.layout.validation.span.required}")
        @Schema(title = "栅格宽度", description = "12 栏离散宽度档位，仅允许 3、4、6、8、12。", example = "6")
        private Integer span;
    }
}
