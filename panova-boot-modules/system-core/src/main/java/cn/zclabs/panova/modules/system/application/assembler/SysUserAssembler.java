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
import cn.zclabs.panova.modules.system.api.org.dto.MemberOptionDTO;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserSignatureVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserDO;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * 系统用户对象转换器（MapStruct）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysUserAssembler
    extends Assembler<SysUser, SysUserVO, SysUserDO>, Assembler.Command<SysUser, SysUserCreateDTO, SysUserUpdateDTO> {

    /**
     * 创建请求转为用户领域实体
     *
     * @param dto 创建请求对象
     * @return {@link SysUser} 用户领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @IgnoreIdField
    @IgnoreAuditAndVersionFields
    @Mapping(target = "lastLoginIp", ignore = true)
    @Mapping(target = "lastLoginTime", ignore = true)
    @Mapping(target = "lastPasswordUpdateTime", ignore = true)
    @Mapping(target = "passwordChangeRequired", ignore = true)
    @Mapping(target = "preferences", ignore = true)
    @Mapping(target = "signatureFileId", ignore = true)
    @Override
    SysUser toCreateEntity(SysUserCreateDTO dto);

    /**
     * 更新请求转为用户领域实体
     *
     * @param dto 更新请求对象
     * @return {@link SysUser} 用户领域实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @IgnoreAuditFields
    @Mapping(target = "account", ignore = true)
    @Mapping(target = "lastLoginIp", ignore = true)
    @Mapping(target = "lastLoginTime", ignore = true)
    @Mapping(target = "lastPasswordUpdateTime", ignore = true)
    @Mapping(target = "passwordChangeRequired", ignore = true)
    @Mapping(target = "preferences", ignore = true)
    @Mapping(target = "signatureFileId", ignore = true)
    @Override
    SysUser toUpdateEntity(SysUserUpdateDTO dto);

    /**
     * 签名文件 → 我的签名，文件的登记时间即签名的更新时间
     *
     * @param file 签名文件
     * @return {@link SysUserSignatureVO} 我的签名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Mapping(target = "fileId", source = "id")
    @Mapping(target = "updatedAt", source = "createdAt")
    @Mapping(target = "version", ignore = true)
    SysUserSignatureVO toSignatureVO(SysFile file);

    /**
     * 领域实体 → 用户上下文摘要（不含审计字段与密码）
     *
     * @param entity 领域实体
     * @return {@link SysUserContextVO.Profile} 用户上下文摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    SysUserContextVO.Profile toContextProfile(SysUser entity);

    /**
     * 工作区成员 → 选人列表的成员选项
     *
     * @param member   工作区有效成员
     * @param deptName 主部门名称，没有主部门时为空
     * @return {@link MemberOptionDTO} 成员选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Mapping(target = "userId", source = "member.id")
    MemberOptionDTO toMemberOption(SysUserContextVO.LeaderCandidate member, String deptName);

    /**
     * 领域实体 → 返回对象
     *
     * @param entity 领域实体
     * @return {@link SysUserVO} {@link SysUser} 响应对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Mapping(target = "joinedTenantCount", ignore = true)
    @Mapping(target = "platformRoleFlag", ignore = true)
    @Mapping(target = "sharedAccountFlag", ignore = true)
    @Mapping(target = "memberStatus", ignore = true)
    SysUserVO toVO(SysUser entity);

    /**
     * 数据对象转视图对象；共享账号标记不在表中，由租户用户分页在查询后单独填充
     *
     * @param dataObject 用户数据对象
     * @return {@link SysUserVO} 用户视图对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @Mapping(target = "sharedAccountFlag", ignore = true)
    SysUserVO toVO(SysUserDO dataObject);

    /**
     * 领域实体 → 数据对象
     *
     * @param entity 领域实体
     * @return {@link SysUserDO} {@link SysUser} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @IgnoreAuditFields
    @IgnoreDeletedField
    @IgnoreTenantField
    @Mapping(target = "joinedTenantCount", ignore = true)
    @Mapping(target = "platformRoleFlag", ignore = true)
    @Mapping(target = "memberStatus", ignore = true)
    SysUserDO toDO(SysUser entity);
}
