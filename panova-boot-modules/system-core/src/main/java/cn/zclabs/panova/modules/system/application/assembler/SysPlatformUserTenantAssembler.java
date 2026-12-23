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

package cn.zclabs.panova.modules.system.application.assembler;

import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.system.controller.vo.user.SysPlatformUserTenantVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

/**
 * 平台侧“用户所属租户”转换器（MapStruct）：租户实体 → 展示对象，{@code expired} 由租户到期判定派生
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysPlatformUserTenantAssembler {

    /**
     * 租户实体 → 用户所属租户展示对象
     *
     * @param tenant 租户实体
     * @return {@link SysPlatformUserTenantVO} 展示对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Mapping(target = "tenantId", source = "id")
    @Mapping(target = "tenantName", source = "name")
    @Mapping(target = "tenantFullName", source = "fullName")
    @Mapping(target = "tenantCode", source = "code")
    @Mapping(target = "tenantStatus", source = "status")
    @Mapping(target = "expired", expression = "java(tenant.isExpired())")
    SysPlatformUserTenantVO toVO(SysTenant tenant);

    /**
     * 租户实体列表 → 用户所属租户展示对象列表
     *
     * @param tenants 租户实体列表
     * @return {@link List} 展示对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysPlatformUserTenantVO> toVOList(List<SysTenant> tenants);
}
