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
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreAuditFields;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreDeletedField;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantInvitationVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantInvitation;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTenantInvitationDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * 租户邀请对象转换器（MapStruct）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-08
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysTenantInvitationAssembler
    extends Assembler<SysTenantInvitation, SysTenantInvitationVO, SysTenantInvitationDO> {

    /**
     * 将邀请 DO 转为 VO，租户名称、被邀请人账号和邀请人姓名由列表查询关联读取
     *
     * @param dataObject 数据对象
     * @return {@link SysTenantInvitationVO} 视图对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @Override
    @Mapping(target = "tenantName", ignore = true)
    @Mapping(target = "inviteeAccount", source = "inviteeIdentifier")
    @Mapping(target = "inviterName", ignore = true)
    SysTenantInvitationVO toVO(SysTenantInvitationDO dataObject);

    /**
     * 领域实体 → 数据对象
     *
     * @param entity 领域实体
     * @return {@link SysTenantInvitationDO} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @Override
    @IgnoreAuditFields
    @IgnoreDeletedField
    SysTenantInvitationDO toDO(SysTenantInvitation entity);
}
