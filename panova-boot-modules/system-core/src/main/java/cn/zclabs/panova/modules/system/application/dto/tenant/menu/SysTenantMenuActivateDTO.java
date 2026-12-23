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

package cn.zclabs.panova.modules.system.application.dto.tenant.menu;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 租户菜单开通批量同步请求，仅平台后台调用
 * 以传入列表替换租户当前已开通菜单，新增保存，未传入的撤销并删除对应租户角色的菜单权限
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Getter
@Setter
@Schema(title = "租户菜单开通批量同步请求", description = "用于按目标菜单列表同步租户已开通的菜单。")
public class SysTenantMenuActivateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 8546428719865942727L;

    /**
     * 目标租户ID
     */
    @NotNull(message = "{system.tenant-menu.validation.tenant.required}")
    @Schema(title = "目标租户 ID", description = "要同步菜单的租户唯一标识，该租户必须存在且尚未归档。", example = "1888888888888888888")
    private Long tenantId;

    /**
     * 期望开通的菜单 ID 列表；空列表代表撤销该租户所有开通
     */
    @NotNull(message = "{system.tenant-menu.validation.menus.required}")
    @Schema(title = "目标菜单", description = "同步后需要保留的菜单标识列表；空列表表示撤销该租户的全部菜单。")
    private List<Long> menuIds;

    /**
     * 租户主记录乐观锁版本号
     */
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "租户版本号", description = "读取租户菜单配置时取得的租户主记录版本号。")
    private Integer version;
}
