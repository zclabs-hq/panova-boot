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

import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.CollectionUtils;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.enums.MenuType;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.application.assembler.SysRoleMenuAssembler;
import cn.zclabs.panova.modules.system.application.dto.role.menu.SysRoleMenuCreateDTO;
import cn.zclabs.panova.modules.system.application.guard.RoleAssignGuard;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuVO;
import cn.zclabs.panova.modules.system.controller.vo.role.menu.SysRoleMenuSelectionVO;
import cn.zclabs.panova.modules.system.controller.vo.role.menu.SysRoleMenuVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRole;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleMenu;
import cn.zclabs.panova.modules.system.domain.repository.SysMenuRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleMenuRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantMenuRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 角色菜单关联应用服务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysRoleMenuService {

    private final SysMenuRepository sysMenuRepository;
    private final SysRoleMenuRepository sysRoleMenuRepository;
    private final SysTenantMenuRepository sysTenantMenuRepository;

    private final OperationLogRecorder operationLog;

    private final SysRoleService sysRoleService;

    private final RoleAssignGuard roleAssignGuard;

    private final UserContextCache userContextCache;

    private final SysRoleMenuAssembler sysRoleMenuAssembler;

    /**
     * 查询角色的所有菜单关联
     *
     * @param roleId 角色ID
     * @return {@link List} 菜单关联列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public List<SysRoleMenuVO> listByRoleId(Long roleId) {
        sysRoleService.getCurrentContextRoleTenantId(roleId);
        return sysRoleMenuRepository.findVOByRoleId(roleId);
    }

    /**
     * 按角色版本校验后更新角色授权菜单，与租户菜单开通/撤销通过 SERIALIZABLE 互保
     * 无实际变化时仍核验旧版本但不推进版本号；有变化时先推进角色版本再执行差集写入
     *
     * @param createDTO 包含 roleId、version 和 menuIds 的请求对象
     * @return {@link Integer} 保存后的角色主记录版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public Integer assign(SysRoleMenuCreateDTO createDTO) {
        Long roleId = createDTO.getRoleId();

        // 1. 查询 WRITE 范围内的角色并校验当前工作区归属与编辑版本
        SysRole role = DataScopeContextHolder.callWithWriteRules(() -> sysRoleService.requireCurrentContextRole(roleId));
        int expectedVersion = VersionChecks.assertMatches(role.getVersion(), createDTO.getVersion());
        Long roleTenantId = UserContextHolder.session().isPlatform() ? null : UserContextHolder.tenantId();

        // 2. 整理提交的菜单 ID，查询菜单定义后排除只用于导航的目录并复核当前仍可分配的菜单范围
        Set<Long> submittedIds = CollectionUtils.toUniqueSet(createDTO.getMenuIds());
        Map<Long, SysMenuVO> menuById = sysMenuRepository.findAll().stream()
            .collect(Collectors.toMap(SysMenuVO::getId, menu -> menu));
        Set<Long> directoryIds = menuById.values().stream()
            .filter(menu -> MenuType.DIRECTORY.matches(menu.getType())).map(SysMenuVO::getId)
            .collect(Collectors.toSet());
        Set<Long> desiredMenuIds = submittedIds.stream().filter(id -> !directoryIds.contains(id))
            .collect(Collectors.toSet());

        validateWorkspaceTypesForRole(roleId, roleTenantId, desiredMenuIds, menuById);

        // 3. 检查操作者能否调整该角色，并比较菜单和角色当前数据范围
        var assignable = roleAssignGuard.assertRoleAdjustable(roleId, desiredMenuIds);

        // 4. 保留操作者可授范围外的原有绑定，避免保存时撤销其无权调整的授权
        List<SysRoleMenu> existingMenus = sysRoleMenuRepository.findByRoleId(roleId);
        Set<Long> existingMenuIds = existingMenus.stream().map(SysRoleMenu::getMenuId).collect(Collectors.toSet());
        assignable.ifPresent(scope -> existingMenuIds.stream()
            .filter(menuId -> !scope.contains(menuId)).forEach(desiredMenuIds::add));

        // 5. 无变化直接返回原版本；有变化先条件推进角色版本再差集写入关系
        if (existingMenuIds.equals(desiredMenuIds)) {
            return role.getVersion();
        }
        VersionChecks.assertUpdated(sysRoleService.incrementVersion(roleId, roleTenantId, expectedVersion));

        List<SysRoleMenu> desiredMenus = desiredMenuIds.stream()
            .map(menuId -> SysRoleMenu.of(roleId, menuId))
            .toList();
        CollectionUtils.handleDifference(existingMenuIds, desiredMenuIds,
            (addSet, removeSet) -> persistRoleMenus(roleId, desiredMenus, addSet, removeSet),
            () -> persistRoleMenus(roleId, desiredMenus, Set.of(), Set.of()));

        Set<Long> affectedUserIds = Set.copyOf(sysRoleService.listAllocatedUserIdsByRoleId(roleId));
        AfterCommitAction.run(() -> userContextCache.evict(affectedUserIds, roleTenantId));
        operationLog.update(roleId, null)
            .record("system.operation.role.menus");
        return expectedVersion + 1;
    }

    /**
     * 校验角色和菜单是否属于同一工作区（平台对平台，租户对已开通的租户菜单）
     *
     * @param roleId         角色 ID，用于记录拒绝原因
     * @param roleTenantId   角色归属租户 ID，{@code null} 表示平台角色
     * @param desiredMenuIds 待授权的菜单 ID 集合
     * @param menuById       已查询到的菜单，按菜单 ID 索引
     * @throws BizException 菜单不存在、超出角色工作区范围或未向目标租户开通时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private void validateWorkspaceTypesForRole(Long roleId, Long roleTenantId, Set<Long> desiredMenuIds,
                                               Map<Long, SysMenuVO> menuById) {
        if (desiredMenuIds.isEmpty()) {
            return;
        }

        // 1. 所有提交的菜单都必须存在
        Set<Long> notFound = desiredMenuIds.stream().filter(id -> !menuById.containsKey(id))
            .collect(Collectors.toSet());
        if (!notFound.isEmpty()) {
            log.warn("角色菜单授权被拒绝，所选菜单中有不存在的记录: roleId={}, missingMenuIds={}", roleId, notFound);
            throw BizException.i18n(ResultCode.NOT_FOUND, "system.role-menu.menu.not-found");
        }

        // 2. 平台角色只接受可用于平台后台的菜单
        if (roleTenantId == null) {
            Set<Long> outOfScope = desiredMenuIds.stream()
                .filter(id -> !WorkspaceType.PLATFORM.in(menuById.get(id).getDomains()))
                .collect(Collectors.toSet());
            if (!outOfScope.isEmpty()) {
                log.warn("平台角色菜单授权被拒绝，所选菜单不支持平台范围: roleId={}, outOfScopeMenuIds={}", roleId,
                    outOfScope);
                throw BizException.i18n("system.role-menu.platform-scope-mismatch");
            }
            return;
        }

        // 3. 租户角色只接受可用于租户工作区且已向该租户开通的菜单
        Set<Long> outOfScope = desiredMenuIds.stream()
            .filter(id -> !WorkspaceType.TENANT.in(menuById.get(id).getDomains()))
            .collect(Collectors.toSet());
        if (!outOfScope.isEmpty()) {
            log.warn("租户角色菜单授权被拒绝，所选菜单不支持租户范围: roleId={}, tenantId={}, outOfScopeMenuIds={}", roleId, roleTenantId, outOfScope);
            throw BizException.i18n("system.role-menu.tenant-scope-mismatch");
        }

        Set<Long> activatedMenuIds = sysTenantMenuRepository.findMenuIdsByTenantId(roleTenantId);
        Set<Long> notActivated = desiredMenuIds.stream()
            .filter(id -> !activatedMenuIds.contains(id))
            .collect(Collectors.toSet());
        if (!notActivated.isEmpty()) {
            log.warn("租户角色菜单授权被拒绝，所选菜单尚未开通: roleId={}, tenantId={}, notActivatedMenuIds={}", roleId, roleTenantId, notActivated);
            throw BizException.i18n(ResultCode.FORBIDDEN, "system.tenant-menu.not-activated");
        }
    }

    /**
     * 查询角色已授权的所有菜单 ID 及角色主记录版本
     *
     * @param roleId 角色ID
     * @return {@link SysRoleMenuSelectionVO} 角色版本与已授权菜单 ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public SysRoleMenuSelectionVO getMenuSelectionByRoleId(Long roleId) {
        SysRole role = sysRoleService.requireCurrentContextRole(roleId);
        return new SysRoleMenuSelectionVO(sysRoleMenuRepository.findMenuIdsByRoleId(roleId), role.getVersion());
    }

    /**
     * 租户菜单变更后同步角色绑定返回的结果：同时区分实际发生绑定变更的角色和需要清缓存的用户
     *
     * @param changedRoleIds  实际新增或移除过菜单绑定的角色 ID 集合（不含无变化角色）
     * @param impactedUserIds 受影响需要失效上下文缓存的用户 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public record RoleBindingSyncResult(Set<Long> changedRoleIds, Set<Long> impactedUserIds) {

        /**
         * 空同步结果常量
         */
        private static final RoleBindingSyncResult EMPTY = new RoleBindingSyncResult(Set.of(), Set.of());

        public RoleBindingSyncResult {
            changedRoleIds = Set.copyOf(Objects.requireNonNullElse(changedRoleIds, Set.of()));
            impactedUserIds = Set.copyOf(Objects.requireNonNullElse(impactedUserIds, Set.of()));
        }

        /**
         * 返回空的同步结果
         *
         * @return {@link RoleBindingSyncResult} 空集合结果
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-20
         */
        public static RoleBindingSyncResult empty() {
            return EMPTY;
        }
    }

    /**
     * 将新开通菜单补授给租户 TENANT_ADMIN，仅补差集且排除目录
     * 角色不存在时跳过
     *
     * @param tenantId         归属租户 ID
     * @param activatedMenuIds 当前开通的全量菜单 ID 集合
     * @return {@link RoleBindingSyncResult} 实际变更的角色与受影响用户集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public RoleBindingSyncResult grantTenantAdminOnActivation(Long tenantId, Collection<Long> activatedMenuIds) {
        // 1. 定位租户内置管理员角色，租户缺少该角色或本次无开通菜单时无需补授
        Long roleId = sysRoleService.getTenantAdminRoleId(tenantId);
        if (roleId == null || ObjectUtils.isEmpty(activatedMenuIds)) {
            return RoleBindingSyncResult.empty();
        }

        // 2. 过滤目录节点，目录只负责导航，不参与授权
        Map<Long, SysMenuVO> menuById = sysMenuRepository.findAll().stream()
            .collect(Collectors.toMap(SysMenuVO::getId, menu -> menu, (first, _) -> first));
        Set<Long> directoryIds = menuById.values().stream()
            .filter(menu -> MenuType.DIRECTORY.matches(menu.getType())).map(SysMenuVO::getId)
            .collect(Collectors.toSet());
        Set<Long> desired = activatedMenuIds.stream()
            .filter(Objects::nonNull).filter(id -> !directoryIds.contains(id))
            .collect(Collectors.toSet());

        // 3. 与已有授权做差集，只补缺失的菜单关联
        Set<Long> existing = sysRoleMenuRepository.findByRoleId(roleId).stream().map(SysRoleMenu::getMenuId)
            .collect(Collectors.toSet());
        Set<Long> missing = desired.stream().filter(id -> !existing.contains(id)).collect(Collectors.toSet());
        if (missing.isEmpty()) {
            return RoleBindingSyncResult.empty();
        }
        List<SysRoleMenu> roleMenus = missing.stream()
            .map(menuId -> sysRoleMenuAssembler.tenantAdminGrant(roleId, menuId))
            .toList();
        sysRoleMenuRepository.saveAll(roleMenus);
        log.info("租户菜单开通已补授租户管理员, tenantId={}, roleId={}, grantedCount={}", tenantId, roleId, missing.size());

        // 4. 返回实际变更角色与该角色绑定的用户，由调用方统一推进角色版本并清除缓存
        return new RoleBindingSyncResult(Set.of(roleId), sysRoleService.listAllocatedUserIdsByRoleId(roleId));
    }

    /**
     * 建租时按平台 COMMON_USER 的授权为租户基础角色补授租户菜单，仅补差集且排除目录
     * 平台基础角色不存在时跳过
     *
     * @param tenantId     归属租户 ID
     * @param tenantRoleId 租户内置基础角色 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @BizTransactional
    public void grantTenantBaseMenus(Long tenantId, Long tenantRoleId) {
        // 1. 在平台工作区读取基础角色中可用于租户的菜单
        Set<Long> desired = listPlatformBaseMenuIds();
        if (tenantRoleId == null || desired.isEmpty()) {
            return;
        }

        // 2. 在目标租户工作区保存授权，确保 sys_role_menu.tenant_id 正确，结束后恢复原工作区
        UserContextHolder.runInWorkspace(tenantId, () -> saveMissingBaseMenus(tenantId, tenantRoleId, desired));
    }

    /**
     * 平台基础角色 COMMON_USER 已授权且适用于租户的非目录菜单
     * 必须在平台工作区调用，租户工作区下查不到平台角色的授权
     *
     * @return {@link Set} 菜单 ID；缺平台基础角色或没有授权时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public Set<Long> listPlatformBaseMenuIds() {
        Long platformBaseRoleId = sysRoleService.getIdByCode(RoleCode.COMMON_USER.getCode());
        if (platformBaseRoleId == null) {
            return Set.of();
        }
        Set<Long> baseMenuIds = sysRoleMenuRepository.findByRoleId(platformBaseRoleId).stream()
            .map(SysRoleMenu::getMenuId).collect(Collectors.toSet());
        if (baseMenuIds.isEmpty()) {
            return Set.of();
        }
        Set<Long> tenantAssignableIds = sysMenuRepository.findNonDirectoryIdsByDomain(WorkspaceType.TENANT.getCode());
        return baseMenuIds.stream().filter(tenantAssignableIds::contains).collect(Collectors.toSet());
    }

    /**
     * 在目标租户中，将新开通且属于平台基础角色的菜单补授给 COMMON_USER
     * 平台基础菜单由调用方预先读取，仅补差集，不收回租户已有授权
     *
     * @param tenantId         归属租户 ID
     * @param baseMenuIds      平台基础角色已授权且可用于租户的菜单，见 {@link #listPlatformBaseMenuIds()}
     * @param activatedMenuIds 当前开通的全量菜单 ID
     * @return {@link RoleBindingSyncResult} 实际变更的角色与受影响用户集合；无补授时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public RoleBindingSyncResult grantTenantBaseOnActivation(Long tenantId, Set<Long> baseMenuIds,
                                                             Collection<Long> activatedMenuIds) {
        Long roleId = sysRoleService.getTenantCommonUserRoleId(tenantId);
        if (roleId == null || ObjectUtils.isEmpty(baseMenuIds) || ObjectUtils.isEmpty(activatedMenuIds)) {
            return RoleBindingSyncResult.empty();
        }
        Set<Long> desired = activatedMenuIds.stream().filter(baseMenuIds::contains).collect(Collectors.toSet());
        if (!saveMissingBaseMenus(tenantId, roleId, desired)) {
            return RoleBindingSyncResult.empty();
        }
        return new RoleBindingSyncResult(Set.of(roleId), sysRoleService.listAllocatedUserIdsByRoleId(roleId));
    }

    /**
     * 给租户基础角色补上还没有的菜单关联，已有的保持不变；调用方负责切到目标租户工作区
     *
     * @param tenantId 归属租户 ID，用于日志
     * @param roleId   租户基础角色 ID
     * @param desired  应有的菜单 ID
     * @return {@code boolean} 有新增关联时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private boolean saveMissingBaseMenus(Long tenantId, Long roleId, Set<Long> desired) {
        Set<Long> existing = sysRoleMenuRepository.findByRoleId(roleId).stream()
            .map(SysRoleMenu::getMenuId).collect(Collectors.toSet());
        List<SysRoleMenu> roleMenus = desired.stream().filter(id -> !existing.contains(id))
            .map(menuId -> SysRoleMenu.of(roleId, menuId)).toList();
        if (roleMenus.isEmpty()) {
            return false;
        }
        sysRoleMenuRepository.saveAll(roleMenus);
        log.info("租户基础角色补授菜单完成, tenantId={}, roleId={}, grantedCount={}", tenantId, roleId, roleMenus.size());
        return true;
    }

    /**
     * 租户撤销菜单后删除租户角色上对应的菜单权限；否则角色仍可能使用已关闭的菜单
     *
     * @param tenantId       归属租户ID
     * @param revokedMenuIds 被撤销的菜单 ID 集合
     * @return {@link RoleBindingSyncResult} 实际变更的角色与受影响用户集合，用于推进角色版本并清除缓存
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public RoleBindingSyncResult revokeTenantBindingsForMenus(Long tenantId, Collection<Long> revokedMenuIds) {
        // 1. 定位持有被撤销菜单且归属当前租户的角色
        Set<Long> tenantRoleIds = listTenantRoleIdsBoundToMenus(tenantId, revokedMenuIds);
        if (tenantRoleIds.isEmpty()) {
            return RoleBindingSyncResult.empty();
        }

        // 2. 一次删除已撤销菜单在这些租户角色上的关联，保留仓储的租户和逻辑删除条件
        sysRoleMenuRepository.removeByRoleIdsAndMenuIds(tenantRoleIds, revokedMenuIds);

        // 3. 返回实际发生变更的角色及所有受影响用户
        return new RoleBindingSyncResult(tenantRoleIds, sysRoleService.listAllocatedUserIdsByRoleIds(tenantRoleIds));
    }

    /**
     * 删除本次取消的角色菜单关联，再批量保存新增关联
     *
     * @param roleId       角色 ID
     * @param desiredMenus 保存后应保留的全部关联
     * @param addSet       新增的菜单 ID
     * @param removeSet    取消授权的菜单 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private void persistRoleMenus(Long roleId, List<SysRoleMenu> desiredMenus, Set<Long> addSet, Set<Long> removeSet) {
        if (!removeSet.isEmpty()) {
            sysRoleMenuRepository.removeByRoleIdAndMenuIds(roleId, removeSet);
        }
        List<SysRoleMenu> toSave = desiredMenus.stream()
            .filter(item -> addSet.contains(item.getMenuId()))
            .toList();
        if (toSave.isEmpty()) {
            return;
        }

        sysRoleMenuRepository.saveAll(toSave);
    }

    /**
     * 查询租户菜单变化会影响哪些用户，只读取数据，不修改角色权限
     *
     * @param tenantId 归属租户ID
     * @param menuIds  受影响菜单 ID 集合
     * @return {@link Set} 用户 ID 集合（去重）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public Set<Long> listTenantRoleUserIdsByMenus(Long tenantId, Collection<Long> menuIds) {
        Set<Long> tenantRoleIds = listTenantRoleIdsBoundToMenus(tenantId, menuIds);
        return sysRoleService.listAllocatedUserIdsByRoleIds(tenantRoleIds);
    }

    /**
     * 查询绑定了给定菜单、且归属指定租户的角色 ID 集合；平台角色不属于任何租户，不纳入结果
     *
     * @param tenantId 归属租户ID
     * @param menuIds  菜单 ID 集合
     * @return {@link Set} 归属该租户的角色 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private Set<Long> listTenantRoleIdsBoundToMenus(Long tenantId, Collection<Long> menuIds) {
        if (ObjectUtils.isEmpty(menuIds)) {
            return Set.of();
        }
        return sysRoleService.listIdsOwnedByTenant(sysRoleMenuRepository.findRoleIdsByMenuIds(menuIds), tenantId);
    }

}
