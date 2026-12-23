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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.CollectionUtils;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.application.dto.role.user.SysRoleUserBindDTO;
import cn.zclabs.panova.modules.system.application.dto.user.role.SysUserRoleQueryDTO;
import cn.zclabs.panova.modules.system.application.guard.RoleAssignGuard;
import cn.zclabs.panova.modules.system.application.guard.TenantMemberGuard;
import cn.zclabs.panova.modules.system.application.guard.UserGuard;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleUserVO;
import cn.zclabs.panova.modules.system.controller.vo.user.role.SysUserRoleListVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.entity.SysUserRole;
import cn.zclabs.panova.modules.system.domain.enums.RoleUserAssignType;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRoleRepository;
import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 用户角色关联应用服务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Service
@RequiredArgsConstructor
public class SysUserRoleService {

    private final OperationLogRecorder operationLog;

    private final SysUserRepository sysUserRepository;
    private final SysUserRoleRepository sysUserRoleRepository;

    private final SysRoleService sysRoleService;

    private final RoleAssignGuard roleAssignGuard;
    private final TenantMemberGuard tenantMemberGuard;
    private final UserGuard userGuard;

    private final IdentifierGenerator identifierGenerator;
    private final UserContextCache userContextCache;

    /**
     * 分页查询指定角色已绑定的用户及其资料
     *
     * @param roleId   角色 ID
     * @param queryDTO 分页查询条件
     * @return {@link RPage} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public RPage<SysRoleUserVO> page(Long roleId, SysUserRoleQueryDTO queryDTO) {
        sysRoleService.getCurrentContextRoleTenantId(roleId);
        return sysUserRoleRepository.findPage(roleId, queryDTO);
    }

    /**
     * 查询指定用户的有效角色及 sys_user.version，供平台角色保存时校验版本
     *
     * @param userId 用户 ID
     * @return {@link SysUserRoleListVO} 用户版本与有效角色列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public SysUserRoleListVO listRolesByUserId(Long userId) {
        tenantMemberGuard.assertCurrentTenantMember(userId);
        SysUser user = Optional.ofNullable(sysUserRepository.findById(userId))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.user.not-found"));
        return new SysUserRoleListVO(sysRoleService.listByUserId(userId), user.getVersion());
    }

    /**
     * 按路径角色 ID 批量绑定或解绑用户；请求体中的角色 ID 必须与路径一致，分配逻辑仍使用路径角色 ID
     *
     * @param roleId  路径中的角色 ID
     * @param bindDTO 角色用户分配请求
     * @throws BizException 路径与请求体的角色 ID 不一致时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @BizTransactional
    public void assignRoleUsers(Long roleId, SysRoleUserBindDTO bindDTO) {
        if (!roleId.equals(bindDTO.getRoleId())) {
            throw BizException.i18n("system.user-role.mismatch");
        }
        assignRoleUsers(roleId, bindDTO.getUserIds(), bindDTO.getType());
    }

    /**
     * 批量绑定或解绑角色，绑定时任一目标用户已持有该角色则拒绝整批写入
     *
     * @param roleId  角色 ID
     * @param userIds 目标用户 ID 集合
     * @param type    绑定或解绑
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @BizTransactional
    public void assignRoleUsers(Long roleId, Collection<Long> userIds, RoleUserAssignType type) {
        // 1. 先校验角色属于当前工作区，阻止平台与租户角色交叉授权
        Long tenantId = sysRoleService.getCurrentContextRoleTenantId(roleId);

        // 2. 去除重复或为空的用户 ID，剩余集合为空时无需写入
        if (ObjectUtils.isEmpty(userIds)) {
            return;
        }

        Set<Long> desiredUserIds = userIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (desiredUserIds.isEmpty()) {
            return;
        }

        // 3. 检查受保护账号和租户成员归属，再校验目标角色是否在操作者可授范围内
        sysUserRepository.findByIds(desiredUserIds).forEach(userGuard::assertProtectedAdminOperable);
        tenantMemberGuard.assertCurrentTenantMembers(desiredUserIds);
        roleAssignGuard.assertRolesAssignable(List.of(roleId));

        // 4. 读取已有绑定，用于判断本次操作是否改变角色关联
        Set<Long> existingUserIds = sysUserRoleRepository.findByRoleIdAndUserIds(roleId, desiredUserIds).stream()
            .map(SysUserRole::getUserId).collect(Collectors.toSet());
        Set<Long> userIdsToEvict = Set.copyOf(desiredUserIds);

        // 5. 批量解除现有绑定，平台工作区实际变更时推进对应账号版本，提交后再清理目标用户的权限缓存
        if (RoleUserAssignType.UNBIND == type) {
            sysUserRoleRepository.removeByRoleIdAndUserIds(roleId, desiredUserIds);
            if (!existingUserIds.isEmpty()) {
                if (tenantId == null) {
                    VersionChecks.assertUpdated(sysUserRepository.incrementVersions(existingUserIds));
                }
                operationLog.update(roleId, null)
                    .record("system.operation.role-users.unbind");
            }
            AfterCommitAction.run(() -> userContextCache.evict(userIdsToEvict, tenantId));
            return;
        }

        // 6. 目标用户都尚未绑定时才批量新增，并发唯一键冲突转为并发冲突；平台工作区实际变更时推进对应账号版本
        if (!existingUserIds.isEmpty()) {
            throw BizException.i18n("system.user-role.already-assigned");
        }
        try {
            sysUserRoleRepository.saveAll(buildUserRoles(desiredUserIds, roleId));
        } catch (DuplicateKeyException ex) {
            throw BizException.of(ResultCode.CONCURRENT_UPDATE);
        }
        if (tenantId == null) {
            VersionChecks.assertUpdated(sysUserRepository.incrementVersions(desiredUserIds));
        }
        operationLog.update(roleId, null).record("system.operation.role-users.bind");
        AfterCommitAction.run(() -> userContextCache.evict(userIdsToEvict, tenantId));
    }

    /**
     * 为新建平台用户初始化角色绑定；仅由新建流程调用，无需页面版本
     *
     * @param userId  新建用户 ID
     * @param roleIds 初始平台角色 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @BizTransactional
    public void initializePlatformRoles(Long userId, Collection<Long> roleIds) {
        if (!UserContextHolder.session().isPlatform()) {
            throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "common.workspace.platform-required");
        }
        Set<Long> desiredRoleIds = validatePlatformRoleIds(roleIds);
        SysUser user = requireOperableUser(userId);
        applyPlatformRoleDiff(user.getId(), desiredRoleIds);
    }

    /**
     * 校验用户版本后使用完整角色 ID 集合替换平台用户的角色绑定；仅修改平台角色绑定，各租户内的角色保持不变
     *
     * @param userId          用户 ID
     * @param roleIds         期望保留的平台角色 ID 集合
     * @param expectedVersion 预期账号乐观锁版本
     * @return {@link Integer} 保存后的账号版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @BizTransactional
    public Integer replacePlatformRoles(Long userId, Collection<Long> roleIds, Integer expectedVersion) {
        // 1. 该用例只允许从平台工作区执行
        if (!UserContextHolder.session().isPlatform()) {
            throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "common.workspace.platform-required");
        }

        // 2. 保存后须至少保留一个角色，提交的角色还须属于平台且可由操作者分配
        Set<Long> desiredRoleIds = validatePlatformRoleIds(roleIds);

        // 3. 确认用户存在、受保护账号允许变更且版本匹配
        SysUser user = requireOperableUser(userId);
        int matchedVersion = VersionChecks.assertMatches(user.getVersion(), expectedVersion);

        // 4. 无变化时直接返回当前版本；有变化时先推进账号版本再按差异增删平台绑定
        Set<Long> existingRoleIds = sysUserRoleRepository.findRoleIdsByUserId(userId);
        if (existingRoleIds.equals(desiredRoleIds)) {
            return user.getVersion();
        }
        VersionChecks.assertUpdated(sysUserRepository.incrementVersion(userId, matchedVersion));

        replaceRoleDiff(userId, existingRoleIds, desiredRoleIds);
        operationLog.update(userId, null)
            .record("system.operation.platform-user.roles");
        AfterCommitAction.run(() -> userContextCache.evict(userId, null));
        return matchedVersion + 1;
    }

    /**
     * 校验平台用户角色列表非空且均归属当前平台工作区并可由操作者分配
     *
     * @param roleIds 提交的角色 ID 集合
     * @return {@link Set} 去重后的合法平台角色 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private Set<Long> validatePlatformRoleIds(Collection<Long> roleIds) {
        Set<Long> desiredRoleIds = CollectionUtils.toUniqueSet(roleIds);
        if (desiredRoleIds.isEmpty()) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "system.user-role.platform-role.required");
        }
        sysRoleService.assertCurrentContextRoles(desiredRoleIds);
        roleAssignGuard.assertRolesAssignable(desiredRoleIds);
        return desiredRoleIds;
    }

    /**
     * 读取目标用户并校验受保护账号操作限制
     *
     * @param userId 目标用户 ID
     * @return {@link SysUser} 可操作的用户实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private SysUser requireOperableUser(Long userId) {
        SysUser user = Optional.ofNullable(sysUserRepository.findById(userId))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.user.not-found"));
        userGuard.assertProtectedAdminOperable(user);
        return user;
    }

    /**
     * 按差集更新新创建平台用户的角色绑定并记录操作日志与缓存失效
     *
     * @param userId         目标用户 ID
     * @param desiredRoleIds 目标平台角色 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private void applyPlatformRoleDiff(Long userId, Set<Long> desiredRoleIds) {
        Set<Long> existingRoleIds = sysUserRoleRepository.findRoleIdsByUserId(userId);
        replaceRoleDiff(userId, existingRoleIds, desiredRoleIds);
        if (!existingRoleIds.equals(desiredRoleIds)) {
            operationLog.update(userId, null)
                .record("system.operation.platform-user.roles");
            AfterCommitAction.run(() -> userContextCache.evict(userId, null));
        }
    }

    /**
     * 计算既有与目标角色集合差集并执行增删
     *
     * @param userId          目标用户 ID
     * @param existingRoleIds 既有角色 ID 集合
     * @param desiredRoleIds  目标角色 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private void replaceRoleDiff(Long userId, Set<Long> existingRoleIds, Set<Long> desiredRoleIds) {
        CollectionUtils.handleDifference(existingRoleIds, desiredRoleIds, (addSet, removeSet) -> {
            if (!removeSet.isEmpty()) {
                sysUserRoleRepository.removeByUserIdAndRoleIds(userId, removeSet);
            }
            if (addSet.isEmpty()) {
                return;
            }

            List<SysUserRole> userRoles = addSet.stream().map(roleId -> SysUserRole.of(userId, roleId)).toList();
            sysUserRoleRepository.saveAll(userRoles);
        });
    }

    /**
     * 检查用户是否持有未删除的特权平台角色（排除默认的 {@code COMMON_USER} 基础角色），查询不受当前工作区限制
     *
     * @param userId 用户 ID
     * @return {@code boolean} 持有特权平台角色返回 {@code true}，纯租户用户或仅持有基础角色返回 {@code false}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public boolean hasPlatformRole(Long userId) {
        return sysRoleService.existsPlatformRoleByUserId(userId);
    }

    /**
     * 绑定指定租户的用户角色，tenantId 不可为空，相同绑定已存在时跳过
     *
     * @param tenantId 租户ID（不可为 NULL）
     * @param userId   用户ID
     * @param roleId   角色ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @BizTransactional
    public void bindUserToTenantScopedRole(Long tenantId, Long userId, Long roleId) {
        if (tenantId == null || userId == null || roleId == null) {
            throw BizException.i18n("system.user-role.selection.incomplete");
        }
        if (sysUserRoleRepository.existsTenantScopedBinding(tenantId, userId, roleId)) {
            return;
        }
        Long id = (Long) identifierGenerator.nextId(null);
        sysUserRoleRepository.saveTenantScopedBinding(id, tenantId, userId, roleId);
    }

    /**
     * 构建用户角色关联集合
     *
     * @param userIds 用户 ID 集合
     * @param roleId  角色 ID
     * @return {@link List} 用户角色关联集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private List<SysUserRole> buildUserRoles(Set<Long> userIds, Long roleId) {
        return userIds.stream().map(userId -> SysUserRole.of(userId, roleId)).toList();
    }
}
