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
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.CollectionUtils;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.modules.system.application.dto.position.role.SysPositionRoleCreateDTO;
import cn.zclabs.panova.modules.system.application.guard.RoleAssignGuard;
import cn.zclabs.panova.modules.system.controller.vo.position.role.SysPositionRoleListVO;
import cn.zclabs.panova.modules.system.domain.entity.SysPosition;
import cn.zclabs.panova.modules.system.domain.entity.SysPositionRole;
import cn.zclabs.panova.modules.system.domain.repository.SysPositionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysPositionRoleRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserPositionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 岗位角色关联应用服务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Service
@RequiredArgsConstructor
public class SysPositionRoleService {

    private final SysPositionRepository sysPositionRepository;
    private final SysPositionRoleRepository sysPositionRoleRepository;
    private final SysUserPositionRepository sysUserPositionRepository;

    private final SysRoleService sysRoleService;

    private final RoleAssignGuard roleAssignGuard;

    private final OperationLogRecorder operationLog;

    private final UserContextCache userContextCache;

    /**
     * 查询岗位的所有角色关联
     *
     * @param positionId 岗位ID
     * @return {@link SysPositionRoleListVO} 岗位角色关联列表及岗位版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public SysPositionRoleListVO listByPositionId(Long positionId) {
        SysPosition position = requirePosition(positionId);
        return new SysPositionRoleListVO(sysPositionRoleRepository.findVOByPositionId(positionId), position.getVersion());
    }

    /**
     * 按提交的角色列表更新岗位绑定，提交后清除该岗位用户的权限缓存
     *
     * @param createDTO 目标岗位、预期版本和应绑定的角色 ID
     * @return {@link Integer} 保存后的岗位版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public Integer assign(SysPositionRoleCreateDTO createDTO) {
        Long positionId = createDTO.getPositionId();

        // 1. 校验岗位存在且版本匹配
        SysPosition position = requirePosition(positionId);
        int expectedVersion = VersionChecks.assertMatches(position.getVersion(), createDTO.getVersion());

        // 2. 去除重复或为空的角色 ID，保留本次选中的角色顺序
        List<Long> roleIds = Objects.requireNonNullElse(createDTO.getRoleIds(), List.of());
        LinkedHashSet<Long> desiredRoleIds = roleIds.stream().filter(Objects::nonNull)
            .collect(Collectors.toCollection(LinkedHashSet::new));

        // 3. 岗位上的角色会授予该岗位用户，须校验角色归属和操作者可授范围
        sysRoleService.assertCurrentContextRoles(desiredRoleIds);
        roleAssignGuard.assertRolesAssignable(desiredRoleIds);

        // 4. 读取现有绑定，无变化直接返回当前版本
        LinkedHashSet<Long> existingRoleIds = sysPositionRoleRepository.findByPositionId(positionId).stream()
            .map(SysPositionRole::getRoleId)
            .collect(Collectors.toCollection(LinkedHashSet::new));
        if (existingRoleIds.equals(desiredRoleIds)) {
            return position.getVersion();
        }

        // 5. 先按预期版本推进岗位版本，再按差异更新绑定
        Long tenantId = UserContextHolder.tenantId();
        VersionChecks.assertUpdated(sysPositionRepository.incrementVersion(positionId, tenantId, expectedVersion));

        CollectionUtils.handleDifference(existingRoleIds, desiredRoleIds, (addSet, removeSet) -> {
            if (!removeSet.isEmpty()) {
                sysPositionRoleRepository.removeByPositionIdAndRoleIds(positionId, removeSet);
            }

            if (addSet.isEmpty()) {
                return;
            }

            List<SysPositionRole> positionRoles = addSet.stream()
                .map(roleId -> SysPositionRole.of(positionId, roleId)).toList();
            sysPositionRoleRepository.saveAll(positionRoles);
        });

        // 6. 事务内先查岗位用户，提交后再清权限缓存
        List<Long> affectedUserIds = List.copyOf(sysUserPositionRepository.findUserIdsByPositionIds(List.of(positionId)));
        AfterCommitAction.run(() -> userContextCache.evict(affectedUserIds, tenantId));
        operationLog.update(positionId, null)
            .record("system.operation.position.roles");
        return expectedVersion + 1;
    }

    /**
     * 按岗位 ID 查询当前工作区岗位，不存在时抛出业务异常
     *
     * @param positionId 岗位 ID
     * @return {@link SysPosition} 岗位实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private SysPosition requirePosition(Long positionId) {
        SysPosition position = sysPositionRepository.findById(positionId);
        if (position == null) {
            throw BizException.i18n("system.user-position.position.invalid");
        }
        return position;
    }

    /**
     * 删除指定岗位集合的全部角色关联，供删除岗位时级联清理，避免残留岗位-角色配置
     *
     * @param positionIds 岗位 ID 集合；为空时不处理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public void removeByPositionIds(Collection<Long> positionIds) {
        sysPositionRoleRepository.removeByPositionIds(positionIds);
    }

}
