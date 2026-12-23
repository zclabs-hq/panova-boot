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

package cn.zclabs.panova.modules.system.application.dto.user.platform;

import cn.zclabs.panova.common.core.FilterPageQuery;
import cn.zclabs.panova.infrastructure.tablefilter.TableFilterIgnore;
import cn.zclabs.panova.modules.system.api.enums.PlatformRoleFilter;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.time.Instant;

/**
 * 平台用户分页查询请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@Schema(title = "平台用户分页查询请求", description = "用于按条件分页查询平台用户列表。")
public class SysPlatformUserQueryDTO extends FilterPageQuery {

    @Serial
    private static final long serialVersionUID = 5249097240986655889L;

    /**
     * 账号（模糊匹配）
     */
    @Schema(title = "账号", description = "按账号筛选，支持模糊匹配。", example = "operator")
    private String account;

    /**
     * 昵称
     */
    @Schema(title = "昵称", description = "用户在系统中展示的昵称。", example = "张三")
    private String nickname;

    /**
     * 真实姓名（模糊匹配）
     */
    @Schema(title = "真实姓名", description = "按真实姓名筛选，支持模糊匹配。", example = "张")
    private String realName;

    /**
     * 手机号（精确匹配）
     */
    @Schema(title = "手机号", description = "按手机号进行精确筛选。", example = "13800138000")
    private String phone;

    /**
     * 状态：0-禁用 1-启用
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;

    /**
     * 用户范围：平台用户、租户用户；不传则不加范围限制
     */
    @Schema(title = "用户范围", description = "用户范围：PLATFORM_USER 表示平台用户，TENANT_USER 表示租户用户；不传不加范围限制。", example = "PLATFORM_USER")
    @TableFilterIgnore
    private PlatformRoleFilter scope;

    /**
     * 创建时间
     */
    @Schema(title = "创建时间", description = "当前记录首次创建的时间。")
    private Instant createdAt;
}
