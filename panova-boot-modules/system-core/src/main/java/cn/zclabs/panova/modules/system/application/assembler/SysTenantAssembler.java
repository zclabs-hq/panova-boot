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

import cn.zclabs.panova.infrastructure.scaffold.Assembler;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.*;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantAggregateVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTenantDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * 租户对象转换器（MapStruct）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Mapper(config = MapStructConfiguration.class, imports = RoleCode.class, uses = SysTenantPlanAssembler.class)
public interface SysTenantAssembler
    extends Assembler<SysTenant, SysTenantVO, SysTenantDO>, Assembler.Command<SysTenant, SysTenantCreateDTO, SysTenantUpdateDTO> {

    /**
     * 创建请求对象 → 领域实体
     *
     * @param dto 创建请求对象
     * @return {@link SysTenant} 租户领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @IgnoreIdField
    @IgnoreAuditAndVersionFields
    @Mapping(target = "status", ignore = true)
    @Override
    @Mapping(target = "planName", ignore = true)
    @Mapping(target = "graceDays", ignore = true)
    @Mapping(target = "planQuotas", ignore = true)
    @Mapping(target = "quotaOverrides", ignore = true)
    SysTenant toCreateEntity(SysTenantCreateDTO dto);

    /**
     * 更新请求对象 → 领域实体
     *
     * @param dto 更新请求对象
     * @return {@link SysTenant} 租户领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @IgnoreAuditFields
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "code", ignore = true)
    @Mapping(target = "ownerUserId", ignore = true)
    @Override
    @Mapping(target = "planName", ignore = true)
    @Mapping(target = "graceDays", ignore = true)
    @Mapping(target = "planQuotas", ignore = true)
    @Mapping(target = "quotaOverrides", ignore = true)
    SysTenant toUpdateEntity(SysTenantUpdateDTO dto);

    /**
     * 把领域实体转成响应对象，保存后返回结果或在服务中组装结果时使用
     *
     * @param entity 租户领域实体
     * @return {@link SysTenantVO} 响应对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Mapping(target = "usage", ignore = true)
    @Mapping(target = "quotaOverrides", qualifiedByName = "quotasToNode")
    SysTenantVO toVO(SysTenant entity);

    /**
     * 领域实体 → 数据对象
     *
     * @param entity 租户领域实体
     * @return {@link SysTenantDO} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Override
    @IgnoreAuditFields
    @IgnoreDeletedField
    @IgnoreTenantField
    @Mapping(target = "planName", ignore = true)
    @Mapping(target = "graceDays", ignore = true)
    @Mapping(target = "planQuotas", ignore = true)
    SysTenantDO toDO(SysTenant entity);

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Override
    @Mapping(target = "graceDays", defaultValue = "0")
    @Mapping(target = "planQuotas", source = "planQuotas")
    SysTenant toEntity(SysTenantDO dataObject);

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Override
    @Mapping(target = "graceDays", defaultValue = "0")
    @Mapping(target = "usage", ignore = true)
    @Mapping(target = "quotaOverrides", qualifiedByName = "storedQuotasToNode")
    SysTenantVO toVO(SysTenantDO dataObject);

    /**
     * 租户所有者转管理员摘要；所有者固定是租户管理员
     *
     * @param owner 所有者
     * @return {@link SysTenantAggregateVO.Admin} 管理员摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Mapping(target = "userId", source = "id")
    @Mapping(target = "roleCode", expression = "java(RoleCode.TENANT_ADMIN.getCode())")
    SysTenantAggregateVO.Admin toAdminSummary(SysUserVO owner);
}
