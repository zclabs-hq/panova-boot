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
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.security.PermissionTokens;
import cn.zclabs.panova.common.tree.FlatTreeBuilder;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.scaffold.AbstractService;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.infrastructure.security.session.SessionRevocationManager;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.enums.MenuType;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.application.assembler.SysAuthMenuTreeAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysMenuAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysMenuTreeAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysTenantMenuAssembler;
import cn.zclabs.panova.modules.system.application.dto.menu.SysMenuCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.menu.SysMenuQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.menu.SysMenuUpdateDTO;
import cn.zclabs.panova.modules.system.application.guard.RoleAssignGuard;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysAuthMenuTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.menu.SysTenantMenuVO;
import cn.zclabs.panova.modules.system.domain.entity.SysMenu;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantMenu;
import cn.zclabs.panova.modules.system.domain.repository.SysMenuRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleMenuRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantMenuRepository;
import com.google.common.collect.ImmutableListMultimap;
import com.google.common.collect.Multimaps;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 菜单应用服务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Service
@RequiredArgsConstructor
public class SysMenuService
    extends AbstractService<SysMenu, SysMenuVO, SysMenuQueryDTO, SysMenuCreateDTO, SysMenuUpdateDTO, SysMenuRepository> {

    private final SysAuthMenuTreeAssembler sysAuthMenuTreeAssembler;
    private final SysMenuAssembler sysMenuAssembler;
    private final SysMenuTreeAssembler sysMenuTreeAssembler;
    private final SysTenantMenuAssembler sysTenantMenuAssembler;

    private final OperationLogRecorder operationLog;

    private final SysMenuRepository sysMenuRepository;
    private final SysRoleMenuRepository sysRoleMenuRepository;
    private final SysTenantMenuRepository sysTenantMenuRepository;

    private final SysRoleService sysRoleService;

    private final RoleAssignGuard roleAssignGuard;

    private final SessionRevocationManager sessionRevocationManager;

    private final UserContextCache userContextCache;

    @Override
    protected SysMenuRepository repository() {
        return sysMenuRepository;
    }

    @Override
    protected SysMenuAssembler assembler() {
        return sysMenuAssembler;
    }

    // ==================== 授权查询，登录导航 / 权限校验 ====================

    /**
     * 按已加载角色返回当前工作区授权的启用菜单和按钮
     * 平台管理员取平台菜单，租户管理员取已开通菜单，其他用户按角色授权
     *
     * @param userId    用户 ID
     * @param roleCodes 用户在当前工作区的角色编码，用于识别平台管理员或租户管理员
     * @param tenantId  当前租户 ID；平台身份为 {@code null}
     * @return {@link List} 该用户被授予的启用菜单（扁平列表）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public List<SysMenuVO> listGrantedMenus(Long userId, List<String> roleCodes, Long tenantId) {
        // 管理员特权同时核对工作区，避免租户内同名角色获得平台菜单
        if (RoleCode.isPlatformAdmin(roleCodes, tenantId)) {
            return listEnabledPlatformMenus();
        }
        if (RoleCode.isTenantAdmin(roleCodes, tenantId)) {
            return listEnabledTenantMenus(tenantId);
        }
        return listRoleGrantedMenus(userId);
    }

    /**
     * 提取授权菜单中的按钮权限码，按逗号拆分并去重
     *
     * @param userId    用户 ID
     * @param roleCodes 该用户在当前租户下的角色编码
     * @param tenantId  当前租户 ID；平台身份为 {@code null}
     * @return {@link List} 按钮权限码列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public List<String> listGrantedPermissions(Long userId, List<String> roleCodes, Long tenantId) {
        return permissionsOf(listGrantedMenus(userId, roleCodes, tenantId));
    }

    /**
     * 从已授权菜单中提取按钮权限，保留首次出现的顺序
     *
     * @param menus 当前工作区的授权菜单
     * @return {@link List} 去重后的权限码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    static List<String> permissionsOf(List<SysMenuVO> menus) {
        return menus.stream()
            .filter(menu -> MenuType.BUTTON.matches(menu.getType()))
            .flatMap(menu -> PermissionTokens.parse(menu.getPermission()).stream())
            .distinct()
            .toList();
    }

    /**
     * 按角色查用户实际被授权的菜单（走用户角色 + 角色菜单绑定），是普通用户导航和按钮权限的来源
     *
     * @param userId 用户 ID
     * @return {@link List} 该用户角色被授权的菜单列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public List<SysMenuVO> listRoleGrantedMenus(Long userId) {
        return sysMenuRepository.findMenusByUserId(userId);
    }

    /**
     * 查询平台管理员可用的全部启用平台域菜单，含跨域公共菜单，不按角色过滤
     *
     * @return {@link List} 平台域启用菜单列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public List<SysMenuVO> listEnabledPlatformMenus() {
        return sysMenuRepository.findEnabledByDomain(WorkspaceType.PLATFORM.getCode());
    }

    /**
     * 返回本租户已开通且启用的菜单，并应用租户显示配置；平台已禁用的菜单不在结果中，供导航和鉴权使用
     *
     * @param tenantId 租户 ID；为 {@code null} 时按未开通处理返回空列表
     * @return {@link List} 本租户已开通且启用的菜单（套用覆写后的扁平列表）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public List<SysMenuVO> listEnabledTenantMenus(Long tenantId) {
        return collectActivatedTenantMenus(tenantId, sysMenuRepository.findEnabledByDomain(WorkspaceType.TENANT.getCode()));
    }

    /**
     * 返回允许分配给租户的菜单 ID，包括已禁用菜单；平台专用菜单不在结果中
     *
     * @return {@link Set} 可分配菜单 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public Set<Long> listTenantAssignableMenuIds() {
        return sysMenuRepository.findAssignableIdsByDomain(WorkspaceType.TENANT.getCode());
    }

    /**
     * 返回允许分配给租户的全部菜单（含目录、页面与按钮及已禁用菜单），供租户开通时自动展开下属按钮
     *
     * @return {@link List} 可分配菜单列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public List<SysMenuVO> listTenantAssignableMenus() {
        return sysMenuRepository.findAllByDomain(WorkspaceType.TENANT.getCode());
    }

    /**
     * 返回租户可分配菜单当前的平台可见性，供开通关系写入初始 {@code visible}
     * 必须拷贝平台菜单原值，不能一律写成显示，否则个人中心、系统设置等隐藏页会进租户侧栏
     *
     * @return {@link Map} 菜单 ID 到可见性的映射；菜单未配置可见性时按显示处理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public Map<Long, Integer> mapAssignableVisible() {
        return sysMenuRepository.findAssignableVisibilityByDomain(WorkspaceType.TENANT.getCode());
    }

    /**
     * 返回菜单管理与角色授权共用的菜单树
     * 平台后台读取全部菜单，租户工作区读取本租户已开通的菜单并应用租户显示配置
     *
     * @return {@link List} 当前工作区菜单树
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public List<SysMenuTreeVO> getTree() {
        if (isPlatformWorkspace()) {
            return buildMenuTree(sysMenuRepository.findAll());
        }

        Long tenantId = requireCurrentTenantId();
        List<SysMenuVO> domainMenus = sysMenuRepository.findAllByDomain(WorkspaceType.TENANT.getCode());
        Map<Long, SysTenantMenu> relationByMenuId = mapActivatedOverridesByMenuId(tenantId);
        if (relationByMenuId.isEmpty()) {
            return List.of();
        }

        Map<Long, SysTenantMenuVO> tenantMenuById = domainMenus.stream()
            .filter(menu -> relationByMenuId.containsKey(menu.getId()))
            .collect(Collectors.toMap(SysMenuVO::getId,
                menu -> toTenantMenuVO(menu, relationByMenuId.get(menu.getId()))));
        List<SysMenuVO> effectiveMenus = collectActivatedTenantMenus(domainMenus, relationByMenuId);
        List<SysMenuTreeVO> tree = buildMenuTree(effectiveMenus);
        attachTenantMenus(tree, tenantMenuById);
        return tree;
    }

    /**
     * 返回当前工作区的角色授权菜单树
     * 内置管理员看到该工作区的完整菜单树，其他操作者仅看到自己获授的菜单及其上级节点
     *
     * @return {@link List} 当前操作者可授出的菜单树
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public List<SysMenuTreeVO> getRoleAssignableTree() {
        List<SysMenuTreeVO> tree = getTree();
        return roleAssignGuard.findAssignableMenuScope()
            .map(menuIds -> pruneTree(tree, menuIds))
            .orElse(tree);
    }

    /**
     * 保留可授菜单和通往这些菜单的上级节点，维持树中的父子关系
     *
     * @param nodes   当前层节点
     * @param menuIds 可授出的菜单 ID
     * @return {@link List} 筛选后的当前层节点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private static List<SysMenuTreeVO> pruneTree(List<SysMenuTreeVO> nodes, Set<Long> menuIds) {
        return nodes.stream()
            .filter(node -> {
                List<SysMenuTreeVO> children = pruneTree(node.getChildren(), menuIds);
                if (menuIds.contains(node.getId()) || !children.isEmpty()) {
                    node.setChildren(children);
                    return true;
                }
                return false;
            })
            .toList();
    }

    /**
     * 返回平台可开通给租户的菜单树；该树属于租户开通用例，不参与菜单管理或角色授权
     *
     * @return {@link List} 租户域可分配菜单树
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public List<SysMenuTreeVO> getTenantAssignableTree() {
        WorkspaceContextGuard.assertPlatform();
        List<SysMenuVO> menus = sysMenuRepository.findAllByDomain(WorkspaceType.TENANT.getCode());
        Set<Long> menuIds = menus.stream().map(SysMenuVO::getId).collect(Collectors.toSet());
        List<SysMenuTreeVO> tree = new ArrayList<>(buildMenuTree(menus));
        // 平台页面不在租户域，单独返回其可分配按钮，保留真实父级且不带入平台页面
        tree.addAll(menus.stream()
            .filter(menu -> MenuType.BUTTON.matches(menu.getType()))
            .filter(menu -> menu.getParentId() != null
                && !Objects.equals(menu.getParentId(), FlatTreeBuilder.ROOT_PARENT_ID)
                && !menuIds.contains(menu.getParentId()))
            .map(sysMenuTreeAssembler::toTreeNode)
            .toList());
        return tree;
    }

    /**
     * 将菜单列表中的导航菜单（目录和菜单，排除 {@link MenuType#BUTTON}）构造成树结构，按钮不进导航树
     *
     * @param menus 全量菜单返回对象列表
     * @return {@link List} 导航菜单树
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public List<SysAuthMenuTreeVO> buildNavMenuTree(Collection<SysMenuVO> menus) {
        // 过滤掉按钮节点，只保留导航菜单（目录 + 菜单）后转成树节点
        List<SysMenuVO> navMenus = menus.stream().filter(menu -> !MenuType.BUTTON.matches(menu.getType())).toList();
        List<SysAuthMenuTreeVO> nodes = sysAuthMenuTreeAssembler.toTreeNodeList(navMenus);
        return buildNavMenuTree(nodes);
    }

    // ==================== 写入，菜单增删改，仅平台后台 ====================

    /**
     * 创建菜单（仅平台后台）
     *
     * @param createDTO 创建请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    @BizTransactional
    public Long create(SysMenuCreateDTO createDTO) {
        // 1. 确认当前是平台身份，并校验父子关系和权限码唯一
        WorkspaceContextGuard.assertPlatform();
        validateParentChildRelation(createDTO.getParentId(), createDTO.getType(), createDTO.getDomains());
        assertPermissionUnique(createDTO.getParentId(), createDTO.getPermission(), null);

        // 2. 保存菜单，可用域和数据权限标记按请求写入，不用库表默认值
        SysMenu menu = toCreateEntity(createDTO);
        menu.setPluginId(normalizeMenuPluginId(menu.getType(), menu.getPluginId()));
        sysMenuRepository.save(menu);

        // 3. 提交后刷新菜单结构版本，新增菜单尚未授权，现有登录不受影响
        Long createdMenuId = menu.getId();
        AfterCommitAction.run(userContextCache::bumpStructureVersion);
        operationLog.create(createdMenuId, null)
            .record("system.operation.menu.create");
        return createdMenuId;
    }

    /**
     * 更新菜单（仅平台后台）
     *
     * @param updateDTO 更新请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    @BizTransactional
    public void update(SysMenuUpdateDTO updateDTO) {
        // 1. 确认当前是平台身份，并校验父子关系和权限码唯一
        WorkspaceContextGuard.assertPlatform();
        validateParentChildRelation(updateDTO.getParentId(), updateDTO.getType(), updateDTO.getDomains());
        assertPermissionUnique(updateDTO.getParentId(), updateDTO.getPermission(), updateDTO.getId());

        // 2. 写入更新，MyBatis-Plus 默认 NOT_NULL 策略，未传字段保持原值
        SysMenu menu = toUpdateEntity(updateDTO);
        // 旧客户端可能只改名称，未提交归属时沿用原值，并用请求中的版本号防止覆盖并发修改
        if (updateDTO.getPluginId() == null && !MenuType.BUTTON.matches(menu.getType())) {
            SysMenu existing = Optional.ofNullable(sysMenuRepository.findById(updateDTO.getId()))
                .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.menu.not-found"));
            menu.setPluginId(existing.getPluginId());
        } else {
            menu.setPluginId(normalizeMenuPluginId(menu.getType(), updateDTO.getPluginId()));
        }
        VersionChecks.assertUpdated(sysMenuRepository.update(menu));

        // 3. 事务内先查受影响用户，提交后按变更情况撤销会话或清理缓存
        boolean revokeSessions = CommonStatus.DISABLED.matches(updateDTO.getStatus());
        Set<Long> affectedUsers = listAffectedUsersOfMenus(List.of(updateDTO.getId()));
        AfterCommitAction.run(() -> {
            userContextCache.bumpStructureVersion();
            applyMenuUserSideEffects(affectedUsers, revokeSessions);
        });
        operationLog.update(updateDTO.getId(), null)
            .record("system.operation.menu.update");
    }

    /**
     * 切换菜单启用 / 禁用状态（仅平台后台）
     *
     * @param menuId 菜单 ID
     * @param status 目标状态：0-禁用 1-启用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @BizTransactional
    public void updateStatus(Long menuId, Integer status) {
        // 1. 确认当前是平台身份，并校验状态取值
        WorkspaceContextGuard.assertPlatform();
        if (CommonStatus.isInvalid(status)) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "common.status.invalid");
        }
        SysMenu menu = Optional.ofNullable(sysMenuRepository.findById(menuId))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.menu.not-found"));
        if (Objects.equals(menu.getStatus(), status)) {
            return;
        }

        // 2. 写入新状态
        menu.setStatus(status);
        VersionChecks.assertUpdated(sysMenuRepository.update(menu));

        // 3. 事务内先查受影响用户，提交后按变更情况撤销会话或清理缓存
        boolean revokeSessions = CommonStatus.DISABLED.matches(status);
        Set<Long> affectedUsers = listAffectedUsersOfMenus(List.of(menuId));
        AfterCommitAction.run(() -> {
            userContextCache.bumpStructureVersion();
            applyMenuUserSideEffects(affectedUsers, revokeSessions);
        });
        operationLog.update(menuId, null)
            .record("system.operation.menu.status");
    }

    /**
     * 批量删除菜单（仅平台后台）
     *
     * @param ids 菜单 ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    @BizTransactional
    public void remove(Collection<Long> ids) {
        WorkspaceContextGuard.assertPlatform();

        if (ObjectUtils.isEmpty(ids)) {
            return;
        }
        List<SysMenu> removedMenus = sysMenuRepository.findByIds(ids);
        sysMenuRepository.removeByIds(ids);
        removedMenus.forEach(menu -> operationLog.delete(menu.getId(), null)
            .record("system.operation.menu.remove"));

        // 提交前查出通过角色使用这些菜单的用户，提交后撤销其会话
        Set<Long> affectedUsers = listAffectedUsersOfMenus(ids);
        AfterCommitAction.run(() -> {
            userContextCache.bumpStructureVersion();
            applyMenuUserSideEffects(affectedUsers, true);
        });
    }

    // ==================== 私有工具，查询装配 / 校验 / 建树 ====================

    /**
     * 判断当前请求是否处于平台工作区，管理端读接口据此切换数据源：
     * 平台读全量菜单，租户只读本租户已开通菜单
     *
     * @return {@code boolean} true 表示平台工作区；false 表示租户工作区（含平台管理员代入后的租户身份）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private boolean isPlatformWorkspace() {
        return UserContextHolder.workspaceType() == WorkspaceType.PLATFORM;
    }

    /**
     * 返回当前租户 ID；缺失时拒绝继续读取，避免租户管理接口回退到平台全量数据
     *
     * @return {@link Long} 当前租户 ID
     * @throws BizException 当前租户上下文缺失时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private Long requireCurrentTenantId() {
        Long tenantId = UserContextHolder.tenantId();
        if (ObjectUtils.isEmpty(tenantId)) {
            throw BizException.i18n(ResultCode.FORBIDDEN, "system.menu.tenant-context.invalid");
        }
        return tenantId;
    }

    /**
     * 从候选菜单中筛选本租户已开通的菜单，并应用租户显示配置
     * 调用方传入启用菜单或全量菜单，分别对应导航和配置场景；开通关系按菜单 ID 建立索引，同时提供显示配置
     *
     * @param tenantId    租户 ID；为 {@code null} 时按未开通处理返回空列表
     * @param domainMenus 租户域菜单池（启用或含禁用，由调用方决定）
     * @return {@link List} 已开通并套用覆写后的菜单扁平列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private List<SysMenuVO> collectActivatedTenantMenus(Long tenantId, List<SysMenuVO> domainMenus) {
        Map<Long, SysTenantMenu> overrideByMenuId = mapActivatedOverridesByMenuId(tenantId);
        if (overrideByMenuId.isEmpty()) {
            return List.of();
        }
        return collectActivatedTenantMenus(domainMenus, overrideByMenuId);
    }

    /**
     * 从指定租户开通关系中筛选并应用显示覆写
     *
     * @param domainMenus      租户域菜单池
     * @param overrideByMenuId 菜单开通关系索引
     * @return {@link List} 已开通且已应用覆写的菜单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private List<SysMenuVO> collectActivatedTenantMenus(
        List<SysMenuVO> domainMenus,
        Map<Long, SysTenantMenu> overrideByMenuId) {
        return domainMenus.stream()
            .filter(menu -> overrideByMenuId.containsKey(menu.getId()))
            .map(menu -> applyOverride(menu, overrideByMenuId.get(menu.getId())))
            .toList();
    }

    /**
     * 批量读取租户菜单开通关系，重复 menuId 保留首条
     * 未开通菜单或租户为空时返回空 Map
     *
     * @param tenantId 租户 ID；为 {@code null} 时按未开通处理返回空 Map
     * @return {@link Map} menuId 到开通关系的索引，含租户覆写字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private Map<Long, SysTenantMenu> mapActivatedOverridesByMenuId(Long tenantId) {
        if (tenantId == null) {
            return Map.of();
        }
        return sysTenantMenuRepository.findByTenantId(tenantId).stream()
            .collect(Collectors.toMap(SysTenantMenu::getMenuId, relation -> relation, (first, _) -> first));
    }

    /**
     * 把租户菜单关系转换为树节点子对象，并补充平台菜单默认值
     *
     * @param menu     平台菜单原值
     * @param relation 租户菜单关系
     * @return {@link SysTenantMenuVO} 租户菜单响应对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private SysTenantMenuVO toTenantMenuVO(SysMenuVO menu, SysTenantMenu relation) {
        return sysTenantMenuAssembler.toTreeRelationVO(relation, menu);
    }

    /**
     * 把租户菜单关系挂到树节点
     *
     * @param nodes          菜单树节点
     * @param tenantMenuById 菜单 ID 到租户菜单关系的索引
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private void attachTenantMenus(
        List<SysMenuTreeVO> nodes,
        Map<Long, SysTenantMenuVO> tenantMenuById) {
        nodes.forEach(node -> {
            node.setTenantMenu(tenantMenuById.get(node.getId()));
            attachTenantMenus(node.getChildren(), tenantMenuById);
        });
    }

    /**
     * 应用租户级显示属性覆写：仅在覆写值非空时改写菜单 VO 的 name / icon / sort / visible
     *
     * @param menu     平台菜单原值
     * @param override 该菜单在当前租户的开通关系（含覆写字段）；为 {@code null} 时不改写
     * @return {@link SysMenuVO} 应用覆写后的菜单 VO（同一 SysMenuVO 实例，原地写入）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private SysMenuVO applyOverride(SysMenuVO menu, SysTenantMenu override) {
        if (override == null) {
            return menu;
        }
        if (StringUtils.isNotBlank(override.getDisplayName())) {
            menu.setName(override.getDisplayName());
        }
        if (StringUtils.isNotBlank(override.getIconOverride())) {
            menu.setIcon(override.getIconOverride());
        }
        if (override.getSortOverride() != null) {
            menu.setSort(override.getSortOverride());
        }
        if (override.getVisible() != null) {
            menu.setVisible(override.getVisible());
        }
        return menu;
    }

    /**
     * 按菜单找到相关角色下的用户；仅查询，不撤销会话或清理缓存
     *
     * @param menuIds 受影响的菜单 ID 集合
     * @return {@link Set} 受影响的用户 ID 集合（去重、不可变）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private Set<Long> listAffectedUsersOfMenus(Collection<Long> menuIds) {
        List<Long> roleIds = sysRoleMenuRepository.findRoleIdsByMenuIds(menuIds);
        if (roleIds.isEmpty()) {
            return Set.of();
        }
        return Set.copyOf(sysRoleService.listAllocatedUserIdsByRoleIds(roleIds));
    }

    /**
     * 按菜单变更结果处理用户会话：禁用或删除时撤销会话，其余场景只清理权限缓存
     *
     * @param affectedUsers  受影响用户 ID 集合（调用方已固定快照）
     * @param revokeSessions true 表示撤销登录态，false 表示仅清理会话权限缓存
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private void applyMenuUserSideEffects(Set<Long> affectedUsers, boolean revokeSessions) {
        if (affectedUsers.isEmpty()) {
            return;
        }
        if (revokeSessions) {
            sessionRevocationManager.revokeUserSessions(affectedUsers);
        } else {
            userContextCache.evict(affectedUsers);
        }
    }

    /**
     * 校验权限标识唯一性（同一父菜单下，单个权限标识不可重复；支持逗号分隔多权限）
     *
     * @param parentId   父菜单 ID
     * @param permission 权限标识（可逗号分隔，如 {@code sys:org:tree,sys:dept:tree}）
     * @param excludeId  更新场景的当前菜单 ID（创建时传 null）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private void assertPermissionUnique(Long parentId, String permission, Long excludeId) {
        List<String> tokens = PermissionTokens.parse(permission);
        if (tokens.isEmpty()) {
            return;
        }
        Set<String> seen = new HashSet<>();
        tokens.stream()
            .filter(token -> !seen.add(token))
            .findFirst()
            .ifPresent(token -> {
                throw BizException.i18n(ResultCode.BAD_REQUEST, "system.menu.permission.duplicate", token);
            });
        Long effectiveParentId = Objects.requireNonNullElse(parentId, FlatTreeBuilder.ROOT_PARENT_ID);

        // 查询同级菜单的按钮权限标识，排除当前菜单（更新场景）
        Set<String> siblingTokens = sysMenuRepository.findButtonsByParentId(effectiveParentId).stream()
            .filter(button -> !Objects.equals(button.getId(), excludeId))
            .flatMap(button -> PermissionTokens.parse(button.getPermission()).stream())
            .collect(Collectors.toSet());
        tokens.stream()
            .filter(siblingTokens::contains)
            .findFirst()
            .ifPresent(token -> {
                throw BizException.i18n(ResultCode.BAD_REQUEST, "system.menu.permission.already-exists", token);
            });
    }

    /**
     * 校验父子节点类型关系：顶级与目录下只允许目录/菜单，菜单下只允许按钮，按钮下不允许任何子节点；
     * 按钮用于平台后台时，父菜单也须支持平台后台
     *
     * @param parentId     父节点 ID，顶级为 {@link FlatTreeBuilder#ROOT_PARENT_ID}
     * @param childType    子节点类型
     * @param childDomains 子节点可用域，仅用于校验按钮是否可用于平台后台
     * @throws BizException 校验不通过时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private void validateParentChildRelation(Long parentId, Integer childType, List<Integer> childDomains) {
        Long effectiveParentId = Objects.requireNonNullElse(parentId, FlatTreeBuilder.ROOT_PARENT_ID);

        // 1. 顶级节点不能是按钮
        if (effectiveParentId == FlatTreeBuilder.ROOT_PARENT_ID) {
            if (MenuType.BUTTON.matches(childType)) {
                throw BizException.i18n("system.menu.button.top-level-forbidden");
            }
            return;
        }

        // 2. 父节点必须存在，并按目录、菜单、按钮限制子类型
        SysMenu parent = Optional.ofNullable(sysMenuRepository.findById(effectiveParentId))
            .orElseThrow(() -> BizException.i18n("system.menu.parent.invalid"));
        if (parent.isButton()) {
            throw BizException.i18n("system.menu.button.child-forbidden");
        }
        if (parent.isMenu() && !MenuType.BUTTON.matches(childType)) {
            throw BizException.i18n("system.menu.menu.child-button-only");
        }
        if (parent.isDirectory() && MenuType.BUTTON.matches(childType)) {
            throw BizException.i18n("system.menu.directory.child-button-forbidden");
        }

        // 3. 按钮只能在父菜单支持平台后台时用于平台后台
        if (MenuType.BUTTON.matches(childType)) {
            assertButtonDomainsWithinParent(parent, childDomains);
        }
    }

    /**
     * 校验按钮可用域，父菜单不含平台域时按钮也不得包含
     * 按钮可在平台父菜单之外增加租户域
     *
     * @param parent        按钮所属的父菜单
     * @param buttonDomains 按钮提交的可用范围，为空（未修改范围）时按通过处理
     * @throws BizException 按钮被授予父菜单不具备的平台域时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private void assertButtonDomainsWithinParent(SysMenu parent, List<Integer> buttonDomains) {
        List<Integer> parentDomains = parent.getDomains();
        boolean platformExceeds = WorkspaceType.PLATFORM.in(buttonDomains) && !WorkspaceType.PLATFORM.in(parentDomains);
        if (platformExceeds) {
            throw BizException.i18n("system.menu.domain-exceeds-parent");
        }
    }

    /**
     * 将菜单列表构造成树（O(n) 分组实现）
     *
     * @param all 菜单返回对象列表
     * @return {@link List} 顶级菜单列表（已嵌套 children）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private List<SysMenuTreeVO> buildMenuTree(List<SysMenuVO> all) {
        List<SysMenuTreeVO> nodes = sysMenuTreeAssembler.toTreeNodeList(all);
        return buildSortedTree(nodes, SysMenuTreeVO::getId, SysMenuTreeVO::getParentId,
            SysMenuTreeVO::getSort, SysMenuTreeVO::setChildren);
    }

    /**
     * 将菜单节点列表构造成树（O(n) 分组实现）
     *
     * @param nodes 全量菜单节点
     * @return {@link List} 根节点列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private List<SysAuthMenuTreeVO> buildNavMenuTree(List<SysAuthMenuTreeVO> nodes) {
        return buildSortedTree(nodes, SysAuthMenuTreeVO::getId, SysAuthMenuTreeVO::getParentId,
            SysAuthMenuTreeVO::getSort, SysAuthMenuTreeVO::setChildren);
    }

    /**
     * 按父节点 ID 分组并按 sort 升序构造成树，父节点缺失的节点不提升为根节点
     *
     * @param nodes          平铺节点
     * @param idGetter       节点 ID 读取方法
     * @param parentIdGetter 父节点 ID 读取方法
     * @param sortGetter     排序值读取方法，空值按 0 处理
     * @param childrenSetter 子节点列表写入方法
     * @param <T>            节点类型
     * @return {@link List} 根节点列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private static <T> List<T> buildSortedTree(List<T> nodes, Function<T, Long> idGetter,
                                               Function<T, Long> parentIdGetter, Function<T, Integer> sortGetter,
                                               BiConsumer<T, List<T>> childrenSetter) {
        // 排序按 sort 升序，空值当 0 处理
        Comparator<T> bySort = Comparator.comparingInt(node -> Objects.requireNonNullElse(sortGetter.apply(node), 0));

        // 按 parentId 一次分组，parentId 为空的根节点统一归到 key=ROOT_PARENT_ID，避免空 key 出错
        ImmutableListMultimap<Long, T> childrenByParent = Multimaps.index(nodes,
            node -> Objects.requireNonNullElse(parentIdGetter.apply(node), FlatTreeBuilder.ROOT_PARENT_ID));

        // 遍历所有节点，把分组后的子节点放到对应父节点下
        nodes.forEach(node ->
            childrenSetter.accept(node, childrenByParent.get(idGetter.apply(node)).stream().sorted(bySort).toList()));

        // 返回顶级节点（归属于根节点分组 key=ROOT_PARENT_ID），按 sort 排序
        return childrenByParent.get(FlatTreeBuilder.ROOT_PARENT_ID).stream().sorted(bySort).toList();
    }

    /**
     * 规范化菜单所属插件标识，按钮类型始终清空，其余类型去除首尾空白并转空串为 null
     *
     * @param menuType 菜单类型编码
     * @param pluginId 原始插件标识
     * @return {@link String} 规范化后的插件标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private static String normalizeMenuPluginId(Integer menuType, String pluginId) {
        if (MenuType.BUTTON.matches(menuType)) {
            return null;
        }
        return StringUtils.trimToNull(pluginId);
    }
}
