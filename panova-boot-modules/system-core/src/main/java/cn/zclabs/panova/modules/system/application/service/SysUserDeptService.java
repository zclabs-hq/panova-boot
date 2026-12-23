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
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserContextUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.user.dept.SysUserDeptVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUserDept;
import cn.zclabs.panova.modules.system.domain.model.SysUserDeptSnapshot;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 用户部门关联应用服务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Service
@RequiredArgsConstructor
public class SysUserDeptService {

    /**
     * 每个部门归属最多设置的直属上级人数
     */
    private static final int MAX_LEADERS = 5;

    private final SysDeptRepository sysDeptRepository;
    private final SysUserDeptRepository sysUserDeptRepository;
    private final SysUserRepository sysUserRepository;

    private final UserContextCache userContextCache;

    /**
     * 查询用户所在启用部门的 ID 和主部门摘要，供登录时组装用户上下文
     * 停用部门不计入所在部门、主部门和负责部门
     *
     * @param userId 用户 ID
     * @return {@link SysUserDeptSnapshot} 用户部门摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public SysUserDeptSnapshot getDeptSnapshot(Long userId) {
        List<SysUserDeptVO> rows = sysUserDeptRepository.findSnapshotRowsByUserId(userId);
        List<Long> deptIds = rows.stream().map(SysUserDeptVO::getDeptId).toList();
        SysUserDeptVO primary = rows.stream()
            .filter(row -> FlagUtils.isTrue(row.getPrimaryFlag())).findFirst().orElse(null);
        Long primaryDeptId = primary == null ? null : primary.getDeptId();
        String primaryDeptName = primary == null ? null : primary.getDeptName();
        List<Long> principalDeptIds = rows.stream()
            .filter(row -> FlagUtils.isTrue(row.getPrincipalFlag())).map(SysUserDeptVO::getDeptId).toList();

        return new SysUserDeptSnapshot(deptIds, primaryDeptId, primaryDeptName, principalDeptIds);
    }

    /**
     * 绑定用户上下文部门配置
     *
     * @param userId        用户 ID
     * @param bindings      部门绑定项列表
     * @param allowedOrgIds 已选择组织 ID 集合
     * @return {@link Set} 已选择部门 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @BizTransactional
    public Set<Long> bindContext(Long userId, List<SysUserContextUpdateDTO.DeptBinding> bindings, Set<Long> allowedOrgIds) {
        // 1. 整理绑定请求，先校验部门归属、主部门和直属上级关系
        List<SysUserContextUpdateDTO.DeptBinding> safeBindings = Objects.requireNonNullElse(bindings, List.of());
        List<SysUserDept> deptBindings = safeBindings.stream()
            .map(dto -> SysUserDept.of(userId, dto.getDeptId(), dto.getPrimaryFlag(), dto.getPrincipalFlag(),
                Objects.requireNonNullElse(dto.getLeaderUserIds(), List.<Long>of()).stream().filter(Objects::nonNull).toList()))
            .toList();
        validateBindings(deptBindings, allowedOrgIds);
        validateLeaders(userId, deptBindings);

        // 2. 校验全部通过后替换关联，空列表表示清空部门绑定
        sysUserDeptRepository.removeByUserId(userId);
        if (!deptBindings.isEmpty()) {
            sysUserDeptRepository.saveAll(deptBindings);
        }

        // 3. 登记当前工作区的用户上下文清理，返回新部门集合供岗位绑定校验
        evictCurrentTenantUserContext(userId);
        return deptBindings.stream().map(SysUserDept::getDeptId).collect(Collectors.toSet());
    }

    /**
     * 校验用户部门绑定：部门不可重复、必须存在、归属于已选组织，且有且仅有一个主部门
     *
     * @param bindings      部门绑定项列表
     * @param allowedOrgIds 已选择组织 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void validateBindings(List<SysUserDept> bindings, Set<Long> allowedOrgIds) {
        // 1. 绑定部门为空，无需校验，直接返回
        if (bindings.isEmpty()) {
            return;
        }

        // 2. 部门必须归属已选组织，未选组织时拒绝绑定
        if (allowedOrgIds.isEmpty()) {
            throw BizException.i18n("system.user-dept.org.required");
        }

        // 3. 遍历绑定项，部门去重（重复即拒绝）并统计主部门数量
        Set<Long> deptIds = new HashSet<>();
        int primaryCount = 0;
        for (SysUserDept binding : bindings) {
            if (!deptIds.add(binding.getDeptId())) {
                throw BizException.i18n("system.user-dept.duplicate");
            }
            if (FlagUtils.isTrue(binding.getPrimaryFlag())) {
                primaryCount++;
            }
        }

        // 4. 批量校验部门存在性，查出数量与请求数量不一致，说明存在无效部门 ID
        Map<Long, Long> orgIdByDeptId = sysDeptRepository.findOrgIdMapByIds(deptIds);
        if (orgIdByDeptId.size() != deptIds.size()) {
            throw BizException.i18n("system.user-dept.dept.invalid");
        }

        // 5. 确认这些部门都属于已选组织
        boolean everyDeptWithinOrg = allowedOrgIds.containsAll(orgIdByDeptId.values());
        if (!everyDeptWithinOrg) {
            throw BizException.i18n("system.user-dept.org.mismatch");
        }

        // 6. 主部门数量必须恰好为 1，多一个或少一个都不允许
        if (primaryCount != 1) {
            throw BizException.i18n("system.user-dept.primary.required");
        }
    }

    /**
     * 校验部门直属上级最多 {@value #MAX_LEADERS} 位、不重复、非本人、属于本工作区且同部门无环
     * 跨部门循环由查询时检测终止，未设置上级时查询回退到主部门
     *
     * @param userId   被配置的用户 ID
     * @param bindings 部门绑定项列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void validateLeaders(Long userId, List<SysUserDept> bindings) {
        // 1. 逐部门检查数量和重复
        List<List<Long>> leaderGroups = bindings.stream()
            .map(binding -> Objects.requireNonNullElse(binding.getLeaderUserIds(), List.<Long>of())).toList();
        if (leaderGroups.stream().anyMatch(leaders -> leaders.size() > MAX_LEADERS)) {
            throw BizException.i18n("system.user-dept.leader.too-many");
        }
        if (leaderGroups.stream().anyMatch(leaders -> leaders.stream().distinct().count() != leaders.size())) {
            throw BizException.i18n("system.user-dept.leader.duplicate");
        }
        Set<Long> leaderIds = leaderGroups.stream().flatMap(List::stream).collect(Collectors.toSet());

        // 2. 没有设置直属上级，无需继续
        if (leaderIds.isEmpty()) {
            return;
        }

        // 3. 上级不能是本人
        if (leaderIds.contains(userId)) {
            throw BizException.i18n("system.user-dept.leader.self");
        }

        // 4. 上级必须是当前工作区的有效成员，一次批量校验
        Long tenantId = UserContextHolder.tenantId();
        Set<Long> activeIds = new HashSet<>(sysUserRepository.findActiveWorkspaceMemberIds(tenantId, leaderIds));
        if (!activeIds.containsAll(leaderIds)) {
            throw BizException.i18n("system.user-dept.leader.invalid");
        }

        // 5. 设置了上级的部门逐个检查上级关系是否回到本人
        bindings.stream().filter(binding -> binding.getLeaderUserIds() != null)
            .forEach(binding -> assertNoLeaderCycle(tenantId, userId, binding.getDeptId(), binding.getLeaderUserIds()));
    }

    /**
     * 从新上级出发，沿本部门已保存的上级关系向上遍历，能走回本人即说明形成循环
     *
     * @param tenantId  租户 ID；平台工作区为 null
     * @param userId    被配置的用户 ID
     * @param deptId    部门 ID
     * @param leaderIds 新设置的直属上级 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void assertNoLeaderCycle(Long tenantId, Long userId, Long deptId, List<Long> leaderIds) {
        // 1. 一次读取当前部门的直属上级关系，以新设置的上级作为查找起点
        Map<Long, List<Long>> leadersByUser = sysUserDeptRepository.findLeaderLinksByDeptId(tenantId, deptId).stream()
            .collect(Collectors.toMap(SysUserDeptVO::getUserId, SysUserDeptVO::getLeaderUserIds, (first, _) -> first));
        Set<Long> visited = new HashSet<>();
        Deque<Long> pending = new ArrayDeque<>(leaderIds);

        // 2. 沿已保存的上级关系遍历，回到本人即拒绝，已访问节点不重复展开
        while (!pending.isEmpty()) {
            Long current = pending.poll();
            if (Objects.equals(current, userId)) {
                throw BizException.i18n("system.user-dept.leader.circular");
            }
            if (visited.add(current)) {
                pending.addAll(leadersByUser.getOrDefault(current, List.of()));
            }
        }
    }

    /**
     * 查询这些用户在指定工作区的部门归属及直属上级，按用户分组
     *
     * @param tenantId 租户 ID；平台工作区为 null
     * @param userIds  用户 ID 集合
     * @return {@link Map} 用户 ID 到其部门归属；没有归属的用户不出现
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public Map<Long, List<SysUserDeptVO>> mapLeaderRowsByUserIds(Long tenantId, Collection<Long> userIds) {
        return sysUserDeptRepository.findLeaderRowsByUserIds(tenantId, userIds).stream()
            .collect(Collectors.groupingBy(SysUserDeptVO::getUserId));
    }

    /**
     * 负责人关系变更后只清当前租户上下文；其他租户的负责部门缓存保持不变
     * 事务内先固定 userId/tenantId，提交后再清缓存
     *
     * @param userId 用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void evictCurrentTenantUserContext(Long userId) {
        Long tenantId = UserContextHolder.tenantId();
        AfterCommitAction.run(() -> userContextCache.evict(userId, tenantId));
    }

}
