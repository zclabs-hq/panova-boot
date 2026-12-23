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

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserContextUpdateDTO;
import cn.zclabs.panova.modules.system.application.guard.UserGuard;
import cn.zclabs.panova.modules.system.controller.vo.user.org.SysUserOrgVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUserOrg;
import cn.zclabs.panova.modules.system.domain.model.SysUserOrgSnapshot;
import cn.zclabs.panova.modules.system.domain.repository.SysOrgRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserOrgRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 用户组织关联应用服务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Service
@RequiredArgsConstructor
public class SysUserOrgService {

    /**
     * 管理端查询任意用户组织关系的权限标识
     *
     * @since 1.0.0 - 2026-02-15
     */
    public static final String LIST_PERMISSION = "sys:user:org:list";

    private final SysOrgRepository sysOrgRepository;
    private final SysUserOrgRepository sysUserOrgRepository;

    private final UserGuard userGuard;

    /**
     * 查询用户关联的全部组织，并返回组织名称等展示信息
     * 供用户编辑和代入前的缓存准备读取目标用户资料，本方法不校验调用方身份，权限由各自的业务入口检查
     *
     * @param userId 用户ID
     * @return {@link List} 组织关联返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public List<SysUserOrgVO> listByUserId(Long userId) {
        return sysUserOrgRepository.findVOByUserId(userId);
    }

    /**
     * 按当前登录身份查询用户组织关系，供组织关系接口使用
     * 本人可读；读取其他用户需要 {@link #LIST_PERMISSION}；内部组装上下文必须走 {@link #listByUserId(Long)}
     *
     * @param userId 用户 ID
     * @return {@link List} 组织关联返回对象列表
     * @throws BizException 当前用户既不是目标用户、也没有管理端列表权限时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public List<SysUserOrgVO> listVisibleByUserId(Long userId) {
        userGuard.assertSelfOrPermission(userId, LIST_PERMISSION, "组织关系");
        return listByUserId(userId);
    }

    /**
     * 查询用户所属启用组织的 ID 和主组织摘要，停用组织不计入
     *
     * @param userId 用户 ID
     * @return {@link SysUserOrgSnapshot} 用户组织摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public SysUserOrgSnapshot getOrgSnapshot(Long userId) {
        List<SysUserOrgVO> rows = sysUserOrgRepository.findSnapshotRowsByUserId(userId);
        List<Long> orgIds = rows.stream().map(SysUserOrgVO::getOrgId).toList();
        SysUserOrgVO primary = rows.stream()
            .filter(row -> FlagUtils.isTrue(row.getPrimaryFlag())).findFirst().orElse(null);
        Long primaryOrgId = primary == null ? null : primary.getOrgId();
        String primaryOrgName = primary == null ? null : primary.getOrgName();

        return new SysUserOrgSnapshot(orgIds, primaryOrgId, primaryOrgName);
    }

    /**
     * 设置用户主组织
     *
     * @param userId 用户ID
     * @param orgId  目标组织ID
     * @return {@code boolean} 主组织标记实际变更时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    boolean updatePrimaryOrg(Long userId, Long orgId) {
        // 1. 先确认用户确实关联了该组织，未关联不允许设为主组织
        List<SysUserOrg> userOrganizations = sysUserOrgRepository.findByUserId(userId);
        boolean exists = userOrganizations.stream().anyMatch(o -> o.getOrgId().equals(orgId));
        if (!exists) {
            throw BizException.i18n("system.user-org.not-linked");
        }

        if (userOrganizations.stream().anyMatch(org -> org.getOrgId().equals(orgId) && org.isPrimary())) {
            return false;
        }

        // 2. 由调用方在同一事务内根据更新结果处理版本和缓存
        return sysUserOrgRepository.updatePrimaryOrg(userId, orgId);
    }

    /**
     * 绑定用户上下文组织配置
     *
     * @param userId   用户 ID
     * @param bindings 组织绑定项列表
     * @return {@link Set} 已配置组织 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @BizTransactional
    public Set<Long> bindContext(Long userId, List<SysUserContextUpdateDTO.OrgBinding> bindings) {
        List<SysUserContextUpdateDTO.OrgBinding> safeBindings = Objects.requireNonNullElse(bindings, List.of());
        List<SysUserOrg> orgBindings = safeBindings.stream()
            .map(dto -> SysUserOrg.of(userId, dto.getOrgId(), dto.getPrimaryFlag()))
            .toList();
        Set<Long> orgIds = validateBindings(orgBindings);
        sysUserOrgRepository.removeByUserId(userId);
        if (!orgBindings.isEmpty()) {
            sysUserOrgRepository.saveAll(orgBindings);
        }
        return orgIds;
    }

    /**
     * 校验用户组织绑定：组织不可重复、必须存在、且有且仅有一个主组织
     *
     * @param bindings 组织绑定项列表
     * @return {@link Set} 已选择组织 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private Set<Long> validateBindings(List<SysUserOrg> bindings) {
        // 1. 绑定组织为空，无需校验，返回空集合
        if (bindings.isEmpty()) {
            return Set.of();
        }

        // 2. 遍历绑定项，组织去重（重复即拒绝）并统计主组织数量
        Set<Long> orgIds = new HashSet<>();
        int primaryCount = 0;
        for (SysUserOrg binding : bindings) {
            if (!orgIds.add(binding.getOrgId())) {
                throw BizException.i18n("system.user-org.duplicate");
            }
            if (FlagUtils.isTrue(binding.getPrimaryFlag())) {
                primaryCount++;
            }
        }

        // 3. 批量校验组织存在性，查出数量与请求数量不一致，说明存在无效组织 ID
        if (sysOrgRepository.countByIds(orgIds) != orgIds.size()) {
            throw BizException.i18n("system.user-org.org.invalid");
        }

        // 4. 主组织数量必须恰好为 1，多一个或少一个都不允许
        if (primaryCount != 1) {
            throw BizException.i18n("system.user-org.primary.required");
        }
        return orgIds;
    }
}
