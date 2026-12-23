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
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.enums.TenantStatus;
import cn.zclabs.panova.modules.system.application.assembler.SysTenantMenuAssembler;
import cn.zclabs.panova.modules.system.application.dto.tenant.menu.SysTenantMenuActivateDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.menu.SysTenantMenuOverrideDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.menu.SysTenantMenuQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.menu.SysTenantPlanMenuResetDTO;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.menu.SysTenantMenuPageVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.menu.SysTenantMenuVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.menu.SysTenantPlanMenuPreviewVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantMenu;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantMenuRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantPlanRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import com.google.common.collect.Sets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 管理租户菜单的开通与显示覆写，提交后清理权限缓存
 * 开通范围由平台维护，租户仅能修改已开通菜单的显示配置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysTenantMenuService {

    private final SysTenantMenuRepository sysTenantMenuRepository;
    private final SysTenantPlanRepository sysTenantPlanRepository;
    private final SysTenantRepository sysTenantRepository;

    private final SysMenuService sysMenuService;
    private final SysRoleMenuService sysRoleMenuService;
    private final SysRoleService sysRoleService;
    private final SysTenantPlanService sysTenantPlanService;
    private final SysTenantService sysTenantService;

    private final OperationLogRecorder operationLog;

    private final SysTenantMenuAssembler sysTenantMenuAssembler;

    private final UserContextCache userContextCache;

    /**
     * 分页查询租户菜单开通关系，指定租户时一并返回租户主记录版本（空结果也返回）
     *
     * @param queryDTO 查询条件
     * @return {@link SysTenantMenuPageVO} 带租户版本的分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Transactional(readOnly = true, rollbackFor = Exception.class)
    public SysTenantMenuPageVO page(SysTenantMenuQueryDTO queryDTO) {
        // 租户菜单开通关系属于平台后台管理数据，且该表不做行级租户隔离
        // 读路径须限定平台身份，避免租户越权查看其他租户的开通情况
        WorkspaceContextGuard.assertPlatform();
        Integer tenantVersion = queryDTO.getTenantId() == null
            ? null
            : sysTenantService.getTenantOrThrow(queryDTO.getTenantId()).getVersion();
        RPage<SysTenantMenuVO> page = sysTenantMenuRepository.findPage(queryDTO);
        return SysTenantMenuPageVO.of(page, tenantVersion);
    }

    /**
     * 平台后台查询可开通给租户的菜单树
     *
     * @return {@link List} 租户域可分配菜单树
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public List<SysMenuTreeVO> listAssignableTree() {
        return sysMenuService.getTenantAssignableTree();
    }

    /**
     * 建租初始化时按套餐开通菜单；仅由新建租户事务调用，无需客户端页面版本
     *
     * @param tenantId 新建租户 ID
     * @param menuIds  初始开通的菜单 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void initializeForNewTenant(Long tenantId, Collection<Long> menuIds) {
        WorkspaceContextGuard.assertPlatform();
        SysTenant tenant = Optional.ofNullable(sysTenantRepository.findById(tenantId))
            .orElseThrow(() -> BizException.i18n("system.tenant.not-found"));
        applyActivation(tenant, menuIds, tenant.getVersion());
    }

    /**
     * 平台后台：校验租户版本后用传入的菜单列表替换租户当前已开通的菜单
     * 撤销菜单时在同一事务中删除租户角色对应权限并推进实际变更角色的版本；事务提交后清除缓存
     *
     * @param activateDTO 同步请求
     * @return {@link Integer} 保存后的租户主记录版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public Integer syncActivation(SysTenantMenuActivateDTO activateDTO) {
        // 1. 确认当前以平台身份登录，并校验目标租户状态与版本
        WorkspaceContextGuard.assertPlatform();
        Long tenantId = activateDTO.getTenantId();
        SysTenant tenant = Optional.ofNullable(sysTenantRepository.findById(tenantId))
            .orElseThrow(() -> BizException.i18n("system.tenant.not-found"));
        if (TenantStatus.ARCHIVED.matches(tenant.getStatus())) {
            throw BizException.i18n("system.tenant-menu.archived.forbidden");
        }
        int expectedVersion = VersionChecks.assertMatches(tenant.getVersion(), activateDTO.getVersion());

        // 2. 应用菜单开通差异与角色同步
        return applyActivation(tenant, activateDTO.getMenuIds(), expectedVersion);
    }

    /**
     * 应用租户菜单差异并同步内置角色授权，推进实际变更的角色版本及租户版本
     *
     * @param tenant           已校验存在性与版本的目标租户
     * @param submittedMenuIds 提交的菜单 ID 列表
     * @param expectedVersion  预期租户版本
     * @return {@link Integer} 操作完成后的租户版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private Integer applyActivation(SysTenant tenant, Collection<Long> submittedMenuIds, int expectedVersion) {
        Long tenantId = tenant.getId();

        // 1. 确认传入的菜单都允许分配给租户，不能把平台专用菜单开给租户
        Set<Long> submittedIds = CollectionUtils.toUniqueSet(submittedMenuIds);
        List<SysMenuVO> tenantMenus = sysMenuService.listTenantAssignableMenus();
        Set<Long> assignableIds = tenantMenus.stream().map(SysMenuVO::getId).collect(Collectors.toSet());
        Set<Long> rejected = submittedIds.stream()
            .filter(id -> !assignableIds.contains(id))
            .collect(Collectors.toSet());
        if (!rejected.isEmpty()) {
            log.warn("租户菜单开通被拒绝，存在不可分配的菜单: tenantId={}, rejectedMenuIds={}", tenantId, rejected);
            throw BizException.i18n("system.menu.not-tenant-assignable");
        }
        // 自动补全已开通页面下的租户域按钮，调用方只需提交目录与页面即可
        Set<Long> desired = new LinkedHashSet<>(SysTenantPlanService.expandTenantButtons(submittedIds, tenantMenus));

        // 2. 新增原来没有的菜单，并删除本次未传入的菜单
        Set<Long> existing = sysTenantMenuRepository.findMenuIdsByTenantId(tenantId);
        Set<Long> revokedMenuIds = new LinkedHashSet<>();
        CollectionUtils.handleDifference(existing, desired, (addSet, removeSet) -> {
            if (!addSet.isEmpty()) {
                Map<Long, Integer> visibleByMenuId = sysMenuService.mapAssignableVisible();
                List<SysTenantMenu> relations = addSet.stream()
                    .map(menuId -> newRelation(tenantId, menuId, visibleByMenuId.getOrDefault(menuId, 1)))
                    .toList();
                sysTenantMenuRepository.saveAll(relations);
            }
            if (removeSet.isEmpty()) {
                return;
            }

            sysTenantMenuRepository.removeByTenantIdAndMenuIds(tenantId, removeSet);
            revokedMenuIds.addAll(removeSet);
        });

        // 3. 同步租户角色授权，撤销已移除菜单并给内置角色补授新菜单，按实际变更角色推进版本
        // 平台基础菜单须在切换到租户前读取
        Set<Long> baseMenuIds = sysRoleMenuService.listPlatformBaseMenuIds();
        SysRoleMenuService.RoleBindingSyncResult syncResult = syncTenantRoleBindings(
            tenantId, revokedMenuIds, desired, baseMenuIds);

        // 4. 菜单或角色绑定有变化时按预期版本递增租户版本号（与是否影响存量用户无关）
        if (revokedMenuIds.isEmpty() && existing.equals(desired) && syncResult.changedRoleIds().isEmpty()) {
            return tenant.getVersion();
        }

        VersionChecks.assertUpdated(sysTenantRepository.incrementVersion(tenantId, expectedVersion));
        operationLog.update(tenantId, tenant.getCode())
            .record("system.operation.tenant.menus");
        Set<Long> userIdsToEvict = Set.copyOf(syncResult.impactedUserIds());
        AfterCommitAction.run(() -> {
            userContextCache.bumpStructureVersion(tenantId);
            userContextCache.evict(userIdsToEvict, tenantId);
        });
        return expectedVersion + 1;
    }

    /**
     * 先切到目标租户再同步角色菜单关系并推进实际变更的角色版本（同事务同一角色仅递增一次），写完恢复平台工作区
     *
     * @param tenantId       目标租户 ID
     * @param revokedMenuIds 本次撤销的菜单 ID
     * @param desiredMenuIds 本次开通的全量菜单 ID
     * @param baseMenuIds    平台基础角色可落到租户的菜单
     * @return {@link SysRoleMenuService.RoleBindingSyncResult} 实际变更的角色与受影响用户集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private SysRoleMenuService.RoleBindingSyncResult syncTenantRoleBindings(Long tenantId,
                                                                            Collection<Long> revokedMenuIds,
                                                                            Collection<Long> desiredMenuIds,
                                                                            Set<Long> baseMenuIds) {
        return UserContextHolder.callInWorkspace(tenantId, () -> {
            SysRoleMenuService.RoleBindingSyncResult revoked = sysRoleMenuService
                .revokeTenantBindingsForMenus(tenantId, revokedMenuIds);
            SysRoleMenuService.RoleBindingSyncResult admin = sysRoleMenuService
                .grantTenantAdminOnActivation(tenantId, desiredMenuIds);
            SysRoleMenuService.RoleBindingSyncResult base = sysRoleMenuService
                .grantTenantBaseOnActivation(tenantId, baseMenuIds, desiredMenuIds);
            Set<Long> changedRoleIds = Sets.union(
                Sets.union(revoked.changedRoleIds(), admin.changedRoleIds()), base.changedRoleIds()).immutableCopy();
            Set<Long> impactedUserIds = Sets.union(
                Sets.union(revoked.impactedUserIds(), admin.impactedUserIds()), base.impactedUserIds()).immutableCopy();
            sysRoleService.incrementVersions(changedRoleIds, tenantId);
            return new SysRoleMenuService.RoleBindingSyncResult(changedRoleIds, impactedUserIds);
        });
    }

    /**
     * 租户后台：覆写已开通菜单的显示属性（不允许新增 / 删除菜单）
     *
     * @param overrideDTO 覆写请求
     * @return {@link Integer} 保存后的关系版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @BizTransactional
    public Integer overrideDisplay(SysTenantMenuOverrideDTO overrideDTO) {
        // 1. 只允许当前租户调用
        Long tenantId = WorkspaceContextGuard.assertTenant();
        Long menuId = overrideDTO.getMenuId();

        // 2. 显示配置接口不得新增菜单开通关系，并防止取消重开后旧 ID 复用
        SysTenantMenu relation = Optional.ofNullable(sysTenantMenuRepository.findByTenantIdAndMenuId(tenantId, menuId))
            .orElseThrow(() -> BizException.i18n(ResultCode.FORBIDDEN, "system.tenant-menu.not-activated"));
        VersionChecks.assertMatchedIdAndVersion(relation, overrideDTO.getId(), overrideDTO.getVersion());

        // 3. 只更新显示信息，值为 NULL 时恢复使用平台菜单的原值
        sysTenantMenuAssembler.updateOverride(overrideDTO, relation);
        VersionChecks.assertUpdated(sysTenantMenuRepository.update(relation));

        // 4. 显示信息变化后，事务内固定受影响用户，提交后再清缓存
        Set<Long> impactedUserIds = Set.copyOf(sysRoleMenuService.listTenantRoleUserIdsByMenus(tenantId, List.of(menuId)));
        AfterCommitAction.run(() -> {
            userContextCache.bumpStructureVersion(tenantId);
            userContextCache.evict(impactedUserIds, tenantId);
        });
        operationLog.update(menuId, null)
            .record("system.operation.tenant.menu-display");
        return relation.getVersion();
    }

    /**
     * 构造租户菜单开通关系初始实体；覆写字段默认 NULL；可见性拷贝平台菜单，避免把隐藏页写成显示
     *
     * @param tenantId 租户ID
     * @param menuId   菜单ID
     * @param visible  平台菜单当前可见性，0-隐藏 1-显示
     * @return {@link SysTenantMenu} 待保存的实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    private SysTenantMenu newRelation(Long tenantId, Long menuId, int visible) {
        return SysTenantMenu.builder()
            .tenantId(tenantId)
            .menuId(menuId)
            .visible(visible)
            .build();
    }

    /**
     * VO 单条查询（详情）
     *
     * @param id 关系主键
     * @return {@link SysTenantMenuVO} 视图对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public SysTenantMenuVO getById(Long id) {
        // 同 page，平台后台管理数据，限定平台身份读取
        WorkspaceContextGuard.assertPlatform();
        return sysTenantMenuRepository.findVOById(id);
    }

    /**
     * 列出按当前套餐重置菜单的差异，不执行写入
     *
     * @param tenantId 租户 ID
     * @return {@link SysTenantPlanMenuPreviewVO} 预览
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @Transactional(readOnly = true, rollbackFor = Exception.class)
    public SysTenantPlanMenuPreviewVO getPlanResetPreview(Long tenantId) {
        WorkspaceContextGuard.assertPlatform();
        SysTenant tenant = sysTenantService.getTenantOrThrow(tenantId);
        var plan = sysTenantPlanService.getById(tenant.getPlanId());
        List<Long> desired = sysTenantPlanService.listActivationMenus(tenant.getPlanId());
        Set<Long> existing = sysTenantMenuRepository.findMenuIdsByTenantId(tenantId);
        Set<Long> desiredSet = Set.copyOf(desired);
        return new SysTenantPlanMenuPreviewVO(plan.getId(), plan.getName(),
            tenant.getVersion(), plan.getVersion(), desired, desired.stream().filter(id -> !existing.contains(id)).toList(),
            existing.stream().filter(id -> !desiredSet.contains(id)).sorted().toList());
    }

    /**
     * 只在租户、套餐、版本号与预览目标菜单集合完全一致时重置菜单
     *
     * @param tenantId 租户 ID
     * @param dto      预览快照
     * @return {@link Integer} 重置后的租户主记录版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public Integer resetByPlan(Long tenantId, SysTenantPlanMenuResetDTO dto) {
        WorkspaceContextGuard.assertPlatform();
        // 1. 校验租户、套餐归属与版本号（在 SERIALIZABLE 事务下执行）
        SysTenant tenant = sysTenantRepository.findById(tenantId);
        var plan = sysTenantPlanRepository.findById(dto.planId());
        if (plan == null || tenant == null || !Objects.equals(tenant.getPlanId(), plan.getId())) {
            throw BizException.of(ResultCode.CONCURRENT_UPDATE);
        }
        int expectedTenantVersion = VersionChecks.assertMatches(tenant.getVersion(), dto.tenantVersion());
        VersionChecks.assertMatches(plan.getVersion(), dto.planVersion());
        if (TenantStatus.ARCHIVED.matches(tenant.getStatus())) {
            throw BizException.i18n("system.tenant-menu.archived.forbidden");
        }

        // 2. 重算补齐父级与按钮后的目标菜单集合，与预览集合不一致时按并发冲突拒绝
        List<Long> desired = sysTenantPlanService.listActivationMenus(plan.getId());
        Set<Long> desiredSet = new HashSet<>(desired);
        Set<Long> expectedSet = new HashSet<>(dto.expectedMenuIds());
        if (!desiredSet.equals(expectedSet)) {
            throw BizException.of(ResultCode.CONCURRENT_UPDATE);
        }

        // 3. 应用菜单重置并同步角色绑定与缓存
        return applyActivation(tenant, desired, expectedTenantVersion);
    }
}
