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

import cn.zclabs.panova.common.core.RPage;
import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 租户菜单开通分页响应，指定租户时即使结果为空也返回租户版本号
 *
 * @param pageNo        当前页码
 * @param pageSize      每页条数
 * @param total         总条数
 * @param totalPages    总页数
 * @param data          当前页数据列表
 * @param tenantVersion 租户版本号；未指定租户查询时为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Schema(title = "租户菜单开通分页响应", description = "返回租户菜单开通分页数据以及目标租户版本号")
public record SysTenantMenuPageVO(
    @Schema(title = "当前页码", description = "当前结果所在的页码，从 1 开始计数。") long pageNo,
    @Schema(title = "每页条数", description = "每页最多返回的记录数。") long pageSize,
    @Schema(title = "总条数", description = "符合查询条件的记录总数。") long total,
    @Schema(title = "总页数", description = "按当前每页条数计算出的总页数。") long totalPages,
    @Schema(title = "当前页数据列表", description = "当前分页查询返回的数据列表。") List<SysTenantMenuVO> data,
    @Schema(title = "租户版本", description = "租户版本号；查询结果为空时仍返回该版本。") Integer tenantVersion
) implements Serializable {

    @Serial
    private static final long serialVersionUID = 6482910374651928374L;

    /**
     * 基于通用分页对象与租户版本构造响应对象
     *
     * @param page          分页结果
     * @param tenantVersion 目标租户版本，未限定租户时为空
     * @return {@link SysTenantMenuPageVO} 带租户版本的分页响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public static SysTenantMenuPageVO of(RPage<SysTenantMenuVO> page, Integer tenantVersion) {
        return new SysTenantMenuPageVO(page.pageNo(), page.pageSize(), page.total(), page.totalPages(),
            page.data(), tenantVersion);
    }
}
