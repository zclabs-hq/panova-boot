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
import cn.zclabs.panova.modules.system.application.dto.org.SysOrgCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.org.SysOrgUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.org.SysOrgTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.org.SysOrgVO;
import cn.zclabs.panova.modules.system.domain.entity.SysOrg;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysOrgDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * 组织对象转换器（MapStruct）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysOrgAssembler
    extends Assembler<SysOrg, SysOrgVO, SysOrgDO>, Assembler.Command<SysOrg, SysOrgCreateDTO, SysOrgUpdateDTO> {

    /**
     * Create请求对象 → 领域实体
     *
     * @param dto 创建请求对象
     * @return {@link SysOrg} 组织领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @IgnoreIdField
    @IgnoreAuditAndVersionFields
    @Override
    SysOrg toCreateEntity(SysOrgCreateDTO dto);

    /**
     * Update请求对象 → 领域实体
     *
     * @param dto 更新请求对象
     * @return {@link SysOrg} 组织领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @IgnoreAuditFields
    @Override
    SysOrg toUpdateEntity(SysOrgUpdateDTO dto);

    /**
     * 领域实体 → 返回对象
     *
     * @param entity 领域实体
     * @return {@link SysOrgVO} {@link SysOrg} 响应对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    SysOrgVO toVO(SysOrg entity);

    /**
     * 数据对象 → 树节点 返回对象
     *
     * @param dataObject 数据对象
     * @return {@link SysOrgTreeVO} 组织树节点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Mapping(target = "children", ignore = true)
    SysOrgTreeVO toTreeVO(SysOrgDO dataObject);

    /**
     * 领域实体 → 数据对象
     *
     * @param entity 领域实体
     * @return {@link SysOrgDO} {@link SysOrg} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @IgnoreAuditFields
    @IgnoreDeletedField
    @IgnoreTenantField
    SysOrgDO toDO(SysOrg entity);
}
