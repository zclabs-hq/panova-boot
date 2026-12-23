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

package cn.zclabs.panova.modules.system.controller.vo.tenant.menu;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 租户菜单开通与覆写响应对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Getter
@Setter
@Builder
@Schema(title = "租户菜单开通关系", description = "租户与已开通菜单之间的一条关联记录。")
public class SysTenantMenuVO implements Serializable {

    @Serial
    private static final long serialVersionUID = -3826019472640518237L;

    /**
     * 租户菜单关系 ID
     */
    @Schema(title = "租户菜单关系 ID", description = "租户与菜单开通关系的唯一编号。")
    private Long id;

    /**
     * 租户菜单关系乐观锁版本号
     */
    @Schema(title = "版本号", description = "租户菜单关系的乐观锁版本号。")
    private Integer version;

    /**
     * 租户ID
     */
    @Schema(title = "租户 ID", description = "用于标识租户的唯一编号。")
    private Long tenantId;

    /**
     * 菜单ID
     */
    @Schema(title = "已开通菜单 ID", description = "用于标识已开通菜单的唯一编号。")
    private Long menuId;

    /**
     * 租户级显示名覆写；NULL 表示沿用平台菜单 name
     */
    @Schema(title = "租户级显示名覆写", description = "租户自定义的菜单显示名称；未覆写时沿用平台菜单名称。")
    private String displayName;

    /**
     * 租户级图标覆写；NULL 表示沿用平台菜单 icon
     */
    @Schema(title = "租户级图标覆写", description = "租户自定义的菜单图标；未覆写时沿用平台菜单图标。")
    private String iconOverride;

    /**
     * 租户级排序覆写；NULL 表示沿用平台菜单 sort
     */
    @Schema(title = "租户级排序覆写", description = "租户自定义的菜单顺序；未覆写时沿用平台菜单顺序。")
    private Integer sortOverride;

    /**
     * 租户级可见性：0-隐藏 1-显示
     */
    @Schema(title = "租户级可见性", description = "租户级可见性：0 表示隐藏，1 表示显示。", example = "1")
    private Integer visible;

    /**
     * 平台菜单原始名称；仅作为菜单树子对象返回，不属于租户菜单关系持久化字段
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(title = "平台菜单原始名称", description = "清空租户显示名覆写后恢复的名称。")
    private String defaultName;

    /**
     * 平台菜单原始图标
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(title = "平台菜单原始图标", description = "清空租户图标覆写后恢复的图标。")
    private String defaultIcon;

    /**
     * 平台菜单原始排序
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(title = "平台菜单原始排序", description = "清空租户排序覆写后恢复的顺序。")
    private Integer defaultSort;

    /**
     * 平台菜单原始可见性
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(title = "平台菜单原始可见性", description = "平台菜单定义的默认可见性。")
    private Integer defaultVisible;
}
