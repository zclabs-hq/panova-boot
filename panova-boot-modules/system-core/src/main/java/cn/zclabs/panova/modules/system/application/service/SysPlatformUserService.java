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

package cn.zclabs.panova.modules.system.application.service;

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.application.assembler.SysPlatformUserTenantAssembler;
import cn.zclabs.panova.modules.system.application.dto.user.platform.SysPlatformUserCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.user.platform.SysPlatformUserQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.user.platform.SysPlatformUserRoleUpdateDTO;
import cn.zclabs.panova.modules.system.application.guard.RoleAssignGuard;
import cn.zclabs.panova.modules.system.controller.vo.user.SysPlatformUserTenantVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantUser;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * 平台用户应用服务：平台用户按“至少持有一个平台角色”定义，不以是否加入租户判断
 * 同一账号在租户内的成员关系与角色不受本服务写操作影响
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Service
@RequiredArgsConstructor
public class SysPlatformUserService {

    private final SysTenantUserRepository sysTenantUserRepository;
    private final SysUserRepository sysUserRepository;

    private final SysRoleService sysRoleService;
    private final SysTenantService sysTenantService;
    private final SysUserRoleService sysUserRoleService;
    private final SysUserService sysUserService;

    private final RoleAssignGuard roleAssignGuard;

    private final SysPlatformUserTenantAssembler sysPlatformUserTenantAssembler;

    /**
     * 分页查询持有平台角色的用户
     *
     * @param queryDTO 查询条件
     * @return {@link RPage} 平台用户分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public RPage<SysUserVO> page(SysPlatformUserQueryDTO queryDTO) {
        WorkspaceContextGuard.assertPlatform();
        return sysUserRepository.findPlatformPage(queryDTO);
    }

    /**
     * 在平台后台查询账号仍为启用成员的租户，并返回租户状态与到期标记
     *
     * @param userId 用户ID
     * @return {@link List} 该账号已加入的租户列表（含租户状态与到期标记）；未加入任何租户返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public List<SysPlatformUserTenantVO> listUserTenants(Long userId) {
        WorkspaceContextGuard.assertPlatform();

        // 1. 按启用的成员关系确定应展示哪些租户
        List<SysTenantUser> memberships = sysTenantUserRepository.findActiveByUserId(userId);
        if (memberships.isEmpty()) {
            return List.of();
        }

        // 2. 批量读取租户资料，保留已停用、已归档或已到期的租户及其状态
        List<Long> tenantIds = memberships.stream().map(SysTenantUser::getTenantId).toList();
        return sysPlatformUserTenantAssembler.toVOList(sysTenantService.listByIds(tenantIds));
    }

    /**
     * 创建平台用户并保存初始平台角色
     *
     * @param createDTO 用户资料、凭据与平台角色
     * @return {@link Long} 新用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @BizTransactional
    public Long create(SysPlatformUserCreateDTO createDTO) {
        // 1. 平台专用用例拒绝租户工作区调用
        WorkspaceContextGuard.assertPlatform();

        // 2. 新建账号前校验初始角色属于平台，选了普通用户角色以外的角色时另查角色分配权限
        sysRoleService.assertCurrentContextRoles(createDTO.getRoleIds());
        assertInitialRolesAssignable(createDTO.getRoleIds());

        // 3. 通过用户服务保存账号资料和登录凭据
        Long userId = sysUserService.create(createDTO);

        // 4. 用提交的角色列表替换用户创建流程绑定的默认角色
        sysUserRoleService.initializePlatformRoles(userId, createDTO.getRoleIds());
        return userId;
    }

    /**
     * 校验创建账号时的附加角色，提交的非空 ID 中含 {@code COMMON_USER} 以外的角色时，
     * 操作者须有角色分配权限且只能分配其可授的角色
     *
     * @param roleIds 提交的初始平台角色 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void assertInitialRolesAssignable(Collection<Long> roleIds) {
        Long commonUserRoleId = sysRoleService.getIdByCode(RoleCode.COMMON_USER.getCode());
        boolean onlyCommonUser = roleIds.stream().filter(Objects::nonNull)
            .allMatch(id -> id.equals(commonUserRoleId));
        if (onlyCommonUser) {
            return;
        }

        StpUtil.checkPermission("sys:role:user:assign");
        roleAssignGuard.assertRolesAssignable(roleIds);
    }

    /**
     * 用提交的角色列表替换平台用户的平台角色
     *
     * @param userId    用户 ID
     * @param updateDTO 保存后应保留的平台角色及预期用户版本
     * @return {@link Integer} 保存后的用户版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @BizTransactional
    public Integer updateRoles(Long userId, SysPlatformUserRoleUpdateDTO updateDTO) {
        // 1. 平台专用用例拒绝租户工作区调用
        WorkspaceContextGuard.assertPlatform();

        // 2. 只允许调整已有平台角色的用户
        if (!sysUserRoleService.hasPlatformRole(userId)) {
            throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "system.user-role.platform-user.required");
        }

        // 3. 用提交的角色列表整份替换其平台角色，各租户里的角色本次保持不变
        return sysUserRoleService.replacePlatformRoles(userId, updateDTO.getRoleIds(), updateDTO.getVersion());
    }
}
