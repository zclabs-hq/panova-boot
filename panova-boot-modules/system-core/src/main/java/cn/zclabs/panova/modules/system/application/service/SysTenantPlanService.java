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

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.tree.FlatTreeBuilder;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.scaffold.AbstractService;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.enums.MenuType;
import cn.zclabs.panova.modules.system.application.assembler.SysTenantPlanAssembler;
import cn.zclabs.panova.modules.system.application.dto.tenant.plan.SysTenantPlanCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.plan.SysTenantPlanQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.plan.SysTenantPlanUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.plan.SysTenantPlanVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantPlan;
import cn.zclabs.panova.modules.system.domain.repository.SysMenuRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantPlanRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 平台套餐维护与租户开通模板
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-08
 */
@Service
@RequiredArgsConstructor
public class SysTenantPlanService extends AbstractService<SysTenantPlan, SysTenantPlanVO, SysTenantPlanQueryDTO,
    SysTenantPlanCreateDTO, SysTenantPlanUpdateDTO, SysTenantPlanRepository> {
    private final SysMenuRepository sysMenuRepository;
    private final SysTenantPlanRepository sysTenantPlanRepository;

    private final SysTenantPlanAssembler sysTenantPlanAssembler;

    private final OperationLogRecorder operationLog;

    @Override
    protected SysTenantPlanRepository repository() {
        return sysTenantPlanRepository;
    }

    @Override
    protected SysTenantPlanAssembler assembler() {
        return sysTenantPlanAssembler;
    }

    @Override
    public RPage<SysTenantPlanVO> page(SysTenantPlanQueryDTO query) {
        WorkspaceContextGuard.assertPlatform();
        return super.page(query);
    }

    @Override
    public SysTenantPlanVO getById(Long id) {
        WorkspaceContextGuard.assertPlatform();
        return super.getById(id);
    }

    /**
     * 创建或换套餐时使用的启用套餐
     *
     * @param currentId 当前已分配的套餐，编辑时保留停用项
     * @return {@link List} 套餐列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    public List<SysTenantPlanVO> listOptions(Long currentId) {
        WorkspaceContextGuard.assertPlatform();
        List<SysTenantPlanVO> plans = new ArrayList<>(sysTenantPlanRepository.findEnabled());
        if (currentId != null && plans.stream().noneMatch(plan -> currentId.equals(plan.getId()))) {
            SysTenantPlanVO current = super.getById(currentId);
            if (current != null) {
                plans.add(current);
            }
        }
        return List.copyOf(plans);
    }

    @Override
    @BizTransactional
    public Long create(SysTenantPlanCreateDTO dto) {
        WorkspaceContextGuard.assertPlatform();
        SysTenantPlan plan = sysTenantPlanAssembler.toCreateEntity(dto);
        checkConfiguration(plan);
        sysTenantPlanRepository.save(plan);
        operationLog.create(plan.getId(), plan.getCode()).record("system.operation.tenant-plan.create");
        return plan.getId();
    }

    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void update(SysTenantPlanUpdateDTO dto) {
        WorkspaceContextGuard.assertPlatform();
        SysTenantPlan plan = sysTenantPlanAssembler.toUpdateEntity(dto);
        checkConfiguration(plan);
        VersionChecks.assertUpdated(sysTenantPlanRepository.update(plan));
        operationLog.update(plan.getId(), plan.getCode()).record("system.operation.tenant-plan.update");
    }

    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void remove(Collection<Long> ids) {
        WorkspaceContextGuard.assertPlatform();

        // 1. 按固定顺序查询待删除套餐，在 SERIALIZABLE 事务下防止删除期间并发分配
        List<SysTenantPlan> plans = ids.stream().distinct().sorted().map(this::requirePlan).toList();
        if (plans.stream().anyMatch(plan -> sysTenantPlanRepository.existsTenantReference(plan.getId()))) {
            throw BizException.i18n("system.tenant-plan.in-use");
        }

        // 2. 校验全部通过后删除，不改动任何租户菜单
        sysTenantPlanRepository.removeByIds(plans.stream().map(SysTenantPlan::getId).toList());
        plans.forEach(plan -> operationLog.delete(plan.getId(), plan.getCode())
            .record("system.operation.tenant-plan.remove"));
    }

    /**
     * 校验可分配套餐存在且启用，调用方须在创建或更新租户的 SERIALIZABLE 事务中调用
     *
     * @param id 套餐 ID
     * @return {@link SysTenantPlan} 启用套餐
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    public SysTenantPlan getAssignable(Long id) {
        SysTenantPlan plan = requirePlan(id);
        if (!CommonStatus.ENABLED.matches(plan.getStatus())) {
            throw BizException.i18n("system.tenant-plan.disabled");
        }
        return plan;
    }

    /**
     * 取得套餐当前有效的目录与页面、补齐可分配父级，并自动展开下属租户域按钮
     *
     * @param id 套餐 ID
     * @return {@link List} 完整开通菜单（含目录、页面与下属按钮）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    public List<Long> listActivationMenus(Long id) {
        SysTenantPlan plan = Optional.ofNullable(sysTenantPlanRepository.findById(id))
            .orElseThrow(() -> BizException.i18n("system.tenant-plan.not-found"));
        Map<Long, SysMenuVO> allTenantMenus = tenantMenus();
        Map<Long, SysMenuVO> navMenus = tenantNavigationMenus(allTenantMenus);
        // 跳过后续已删除或不再开放给租户的菜单，再补齐目录并展开页面下属按钮
        List<Long> validNavIds = plan.getMenuIds().stream().filter(navMenus::containsKey).toList();
        List<Long> completedNavIds = completeParents(validNavIds, navMenus);
        return expandTenantButtons(completedNavIds, allTenantMenus.values());
    }

    /**
     * 按主键查询套餐，不存在时抛出未找到异常
     *
     * @param id 套餐 ID
     * @return {@link SysTenantPlan} 套餐
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    private SysTenantPlan requirePlan(Long id) {
        return Optional.ofNullable(sysTenantPlanRepository.findById(id))
            .orElseThrow(() -> BizException.i18n("system.tenant-plan.not-found"));
    }

    /**
     * 检查状态、编码和菜单范围；配额在请求转换时校验，天数范围由请求注解和数据库约束保证
     *
     * @param plan 待保存套餐
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    private void checkConfiguration(SysTenantPlan plan) {
        // 1. 检查状态取值和套餐编码唯一性
        if (CommonStatus.isInvalid(plan.getStatus())) {
            throw BizException.i18n("system.tenant-plan.invalid");
        }
        if (sysTenantPlanRepository.existsByCode(plan.getCode(), plan.getId())) {
            throw BizException.i18n("system.tenant-plan.code-exists");
        }

        // 2. 套餐模板只保存租户域目录与页面（拒绝按钮），校验后补齐必要的上级目录
        Map<Long, SysMenuVO> navMenus = tenantNavigationMenus(tenantMenus());
        if (plan.getMenuIds() == null || plan.getMenuIds().stream().anyMatch(id -> !navMenus.containsKey(id))) {
            throw BizException.i18n("system.tenant-plan.menu-invalid");
        }
        plan.setMenuIds(completeParents(plan.getMenuIds(), navMenus));
    }

    /**
     * 读取可用于租户工作区的菜单，补齐父级时复用本次查询结果
     *
     * @return {@link Map} 菜单映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    private Map<Long, SysMenuVO> tenantMenus() {
        return sysMenuRepository.findAllByDomain(WorkspaceType.TENANT.getCode()).stream()
            .collect(Collectors.toMap(SysMenuVO::getId, Function.identity()));
    }

    /**
     * 从租户域菜单中筛选目录与页面，排除按钮；套餐模板只维护目录与页面
     *
     * @param tenantMenus 租户域全部菜单映射
     * @return {@link Map} 仅含目录与页面的租户域菜单映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    private static Map<Long, SysMenuVO> tenantNavigationMenus(Map<Long, SysMenuVO> tenantMenus) {
        return tenantMenus.entrySet().stream()
            .filter(entry -> !MenuType.BUTTON.matches(entry.getValue().getType()))
            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    /**
     * 为已开通的目录与页面补全下属租户域按钮，保持原顺序并去重
     *
     * @param baseIds     已确认开通的菜单 ID
     * @param tenantMenus 租户域全部菜单（含按钮）
     * @return {@link List} 包含下属按钮的完整开通菜单 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    public static List<Long> expandTenantButtons(Collection<Long> baseIds, Collection<SysMenuVO> tenantMenus) {
        Set<Long> expanded = new LinkedHashSet<>(baseIds);
        for (SysMenuVO menu : tenantMenus) {
            if (MenuType.BUTTON.matches(menu.getType()) && expanded.contains(menu.getParentId())) {
                expanded.add(menu.getId());
            }
        }
        return List.copyOf(expanded);
    }

    /**
     * 为套餐目录与页面补齐租户可用的上级目录；父级不可分配或出现循环时拒绝保存
     *
     * @param ids   原始选择（仅目录与页面）
     * @param menus 租户域目录与页面
     * @return {@link List} 完整目录与页面 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    private static List<Long> completeParents(List<Long> ids, Map<Long, SysMenuVO> menus) {
        Set<Long> selected = new LinkedHashSet<>();
        for (Long id : ids) {
            Set<Long> visited = new HashSet<>();
            Long current = id;
            while (current != null && !Objects.equals(current, FlatTreeBuilder.ROOT_PARENT_ID)) {
                if (!visited.add(current) || !menus.containsKey(current)) {
                    throw BizException.i18n("system.tenant-plan.menu-invalid");
                }
                selected.add(current);
                current = menus.get(current).getParentId();
            }
        }
        return List.copyOf(selected);
    }
}
