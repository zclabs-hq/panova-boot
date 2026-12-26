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
import cn.zclabs.panova.modules.system.controller.vo.dept.SysDeptTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.dept.SysDeptVO;
import cn.zclabs.panova.modules.system.controller.vo.org.SysOrgTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.org.SysOrgVO;
import cn.zclabs.panova.modules.system.controller.vo.position.SysPositionVO;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleVO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysPasswordSettingVO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysRuntimeSettingVO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingViewVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO.*;
import cn.zclabs.panova.modules.system.controller.vo.user.dept.SysUserDeptVO;
import cn.zclabs.panova.modules.system.controller.vo.user.org.SysUserOrgVO;
import cn.zclabs.panova.modules.system.controller.vo.user.position.SysUserPositionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import org.mapstruct.Ignored;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

/**
 * 用户上下文对象转换器（MapStruct）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysUserContextAssembler {

    /**
     * 角色 返回对象 → 上下文角色摘要
     *
     * @param role 角色 返回对象
     * @return {@link RoleSummary} 角色摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    RoleSummary toRoleSummary(SysRoleVO role);

    /**
     * 租户实体转为当前租户摘要
     *
     * @param tenant 租户实体
     * @return {@link TenantSummary} 当前租户摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Ignored(targets = "subscriptionStatus")
    TenantSummary toTenantSummary(SysTenant tenant);

    /**
     * 组织 返回对象 → 上下文组织摘要
     *
     * @param org      组织返回对象
     * @param relation 用户组织关系
     * @return {@link OrgSummary} 组织摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Mapping(target = "id", source = "org.id")
    @Mapping(target = "name", source = "org.name")
    @Mapping(target = "code", source = "org.code")
    @Mapping(target = "primaryFlag", source = "relation.primaryFlag")
    OrgSummary toOrgSummary(SysOrgVO org, SysUserOrgVO relation);

    /**
     * 部门 返回对象 → 上下文部门摘要；直属上级列表需要用户与成员关系，无法由这两个入参得出，
     * 由 {@code SysUserService} 回填
     *
     * @param dept     部门返回对象
     * @param relation 用户部门关系
     * @return {@link DeptSummary} 部门摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Mapping(target = "id", source = "dept.id")
    @Mapping(target = "name", source = "dept.name")
    @Mapping(target = "code", source = "dept.code")
    @Mapping(target = "orgId", source = "dept.orgId")
    @Mapping(target = "primaryFlag", source = "relation.primaryFlag")
    @Mapping(target = "principalFlag", source = "relation.principalFlag")
    @Mapping(target = "leaderUserIds", source = "relation.leaderUserIds")
    @Ignored(targets = "leaders")
    DeptSummary toDeptSummary(SysDeptVO dept, SysUserDeptVO relation);

    /**
     * 岗位 返回对象 → 上下文岗位摘要
     *
     * @param position 岗位返回对象
     * @param relation 用户岗位关系
     * @return {@link PositionSummary} 岗位摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Mapping(target = "id", source = "position.id")
    @Mapping(target = "name", source = "position.name")
    @Mapping(target = "code", source = "position.code")
    @Mapping(target = "deptId", source = "relation.deptId")
    @Mapping(target = "deptName", source = "relation.deptName")
    @Mapping(target = "primaryFlag", source = "relation.primaryFlag")
    PositionSummary toPositionSummary(SysPositionVO position, SysUserPositionVO relation);

    /**
     * 组织树节点 返回对象 → 上下文组织树节点
     *
     * @param org 组织树节点 返回对象
     * @return {@link OrgTreeSummary} 组织树节点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    OrgTreeSummary toOrgTreeSummary(SysOrgTreeVO org);

    /**
     * 部门树节点 返回对象 → 上下文部门树节点
     *
     * @param dept 部门树节点 返回对象
     * @return {@link DeptTreeSummary} 部门树节点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    DeptTreeSummary toDeptTreeSummary(SysDeptTreeVO dept);

    /**
     * 角色返回对象列表 → 上下文角色摘要列表
     *
     * @param roles 角色返回对象列表
     * @return {@link List} 角色摘要列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    List<RoleSummary> toRoleSummaries(List<SysRoleVO> roles);

    /**
     * 组织树节点返回对象列表 → 上下文组织树节点列表
     *
     * @param organizations 组织树节点返回对象列表
     * @return {@link List} 组织树节点列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<OrgTreeSummary> toOrgTreeSummaries(List<SysOrgTreeVO> organizations);

    /**
     * 部门树节点返回对象列表 → 上下文部门树节点列表
     *
     * @param departments 部门树节点返回对象列表
     * @return {@link List} 部门树节点列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<DeptTreeSummary> toDeptTreeSummaries(List<SysDeptTreeVO> departments);

    /**
     * 从系统设置中提取会话所需的外观、水印、密码修改规则、任务面板显示天数和单次导出上限
     *
     * @param view 完整设置视图；为空时返回空，表示运行时设置读取失败
     * @return {@link SysRuntimeSettingVO} 会话运行时设置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Mapping(target = "passwordRule", source = "passwordPolicy")
    @Mapping(target = "taskListDays", source = "excelPolicy.taskListDays")
    @Mapping(target = "maxExportDocuments", source = "excelPolicy.maxExportDocuments")
    SysRuntimeSettingVO toRuntimeSettings(SysSettingViewVO view);

    /**
     * 密码策略转前端校验用的改密规则，不带过期天数
     *
     * @param policy 密码策略
     * @return {@link SysRuntimeSettingVO.PasswordRule} 改密规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    SysRuntimeSettingVO.PasswordRule toPasswordRule(SysPasswordSettingVO policy);
}
