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
import cn.zclabs.panova.common.enums.LeaderState;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.modules.system.api.org.SysDirectLeaderApi;
import cn.zclabs.panova.modules.system.api.org.dto.DirectLeaderResultDTO;
import cn.zclabs.panova.modules.system.controller.vo.user.dept.SysUserDeptVO;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 按当前工作区解析用户的直属上级，供消息和工作流调用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Service
@RequiredArgsConstructor
public class SysDirectLeaderApiService implements SysDirectLeaderApi {

    private final SysUserDeptService sysUserDeptService;

    private final SysDeptRepository sysDeptRepository;
    private final SysUserDeptRepository sysUserDeptRepository;
    private final SysUserRepository sysUserRepository;

    /**
     * 本人是负责人时向上查找的最大部门层数，避免异常层级导致查找无法结束
     */
    private static final int MAX_DEPT_LEVELS = 32;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    public DirectLeaderResultDTO getDirectLeaders(Long userId, Long billDeptId, int level) {
        List<DirectLeaderResultDTO> levels = climb(userId, billDeptId, level, false);
        // 循环只在闭合的那一级报告，更高层级按到顶处理
        return levels.size() == level ? levels.getLast() : DirectLeaderResultDTO.none(LeaderState.TOP);
    }

    @Override
    public List<DirectLeaderResultDTO> listDirectLeaderLevels(Long userId, Long billDeptId, int levels) {
        return climb(userId, billDeptId, levels, true);
    }

    /**
     * 查询目标级时只判断该级的循环，试算整条路径时也要说明提前停止的原因
     *
     * @param userId     起点用户
     * @param billDeptId 单据部门
     * @param levels     向上级数
     * @param allLevels  是否需要全部层级的结果
     * @return {@link List} 各级上级及停止原因
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private List<DirectLeaderResultDTO> climb(Long userId, Long billDeptId, int levels, boolean allLevels) {
        // 1. 校验查找起点和级数，记录已出现的人员以排除循环
        if (userId == null || levels < 1) {
            throw new IllegalArgumentException("userId 不能为空且 levels 至少为 1");
        }
        Long tenantId = UserContextHolder.tenantId();
        Set<Long> visited = new HashSet<>(Set.of(userId));
        List<Long> current = List.of(userId);

        // 2. 每层只查一次，遇到空层时再放开已访问人员过滤，区分到顶和循环
        List<DirectLeaderResultDTO> result = new ArrayList<>();
        for (int level = 0; level < levels; level++) {
            List<Long> next = listNextLevel(tenantId, current, billDeptId, visited);
            if (next.isEmpty()) {
                boolean cycle = (allLevels || level == levels - 1)
                    && !listNextLevel(tenantId, current, billDeptId, Set.of()).isEmpty();
                result.add(DirectLeaderResultDTO.none(cycle ? LeaderState.CYCLE : LeaderState.TOP));
                break;
            }
            result.add(DirectLeaderResultDTO.found(next));
            visited.addAll(next);
            current = next;
        }
        return result;
    }

    /**
     * 解析这一级所有人的上级：先取显式设置的直属上级，没有时改查主部门负责人
     *
     * @param tenantId   租户 ID；平台工作区为 null
     * @param people     这一级的用户
     * @param billDeptId 单据所属部门 ID，可为空
     * @param visited    已经出现过的用户，不会再作为上级返回
     * @return {@link List} 上一级用户 ID，保持解析顺序；全部找不到时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private List<Long> listNextLevel(Long tenantId, List<Long> people, Long billDeptId, Set<Long> visited) {
        Map<Long, List<SysUserDeptVO>> rowsByUser = sysUserDeptService.mapLeaderRowsByUserIds(tenantId, people);

        // 1. 单据部门、主部门两处设置的上级一次批量校验，离开工作区或被停用的视为没有设置
        Set<Long> configuredIds = rowsByUser.values().stream().flatMap(List::stream)
            .flatMap(row -> leadersOf(row).stream()).collect(Collectors.toSet());
        Set<Long> activeIds = new HashSet<>(sysUserRepository.findActiveWorkspaceMemberIds(tenantId, configuredIds));

        // 2. 逐人取单据部门、主部门显式设置的上级，都没有的记下主部门，再批量查询负责人
        Map<Long, List<Long>> leadersByPerson = new HashMap<>();
        Map<Long, Long> fallbackDeptIds = new HashMap<>();
        for (Long person : people) {
            List<SysUserDeptVO> rows = rowsByUser.getOrDefault(person, List.of());
            List<Long> configured = pickConfiguredLeaders(rows, billDeptId, activeIds, visited);
            if (!configured.isEmpty()) {
                leadersByPerson.put(person, configured);
                continue;
            }
            rows.stream().filter(row -> FlagUtils.isTrue(row.getPrimaryFlag())).findFirst()
                .ifPresent(primary -> fallbackDeptIds.put(person, primary.getDeptId()));
        }
        leadersByPerson.putAll(mapPrincipalLeaders(tenantId, fallbackDeptIds, visited));

        // 3. 按这一级的人员顺序合并去重
        return people.stream()
            .flatMap(person -> leadersByPerson.getOrDefault(person, List.of()).stream())
            .distinct()
            .toList();
    }

    /**
     * 取显式设置的有效直属上级：单据部门优先，该部门没有有效上级时再看主部门；
     * 同一部门设置了多位上级时全部返回，仅排除已失效的上级
     *
     * @param rows       该用户在当前工作区的部门归属
     * @param billDeptId 单据所属部门 ID，可为空
     * @param activeIds  仍是工作区有效成员的用户
     * @param visited    已经出现过的用户
     * @return {@link List} 直属上级；两处都没有有效设置时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private List<Long> pickConfiguredLeaders(List<SysUserDeptVO> rows, Long billDeptId, Set<Long> activeIds,
                                             Set<Long> visited) {
        return rows.stream()
            .filter(row -> Objects.equals(row.getDeptId(), billDeptId) || FlagUtils.isTrue(row.getPrimaryFlag()))
            // 单据部门排在主部门之前；两者是同一个部门时只会命中一次
            .sorted(Comparator.comparing((SysUserDeptVO row) -> !Objects.equals(row.getDeptId(), billDeptId)))
            .map(row -> leadersOf(row).stream().filter(id -> activeIds.contains(id) && !visited.contains(id)).toList())
            .filter(leaders -> !leaders.isEmpty())
            .findFirst()
            .orElse(List.of());
    }

    /**
     * 读取归属行上设置的直属上级，未设置时返回空列表
     *
     * @param row 部门归属
     * @return {@link List} 直属上级用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private List<Long> leadersOf(SysUserDeptVO row) {
        return Objects.requireNonNullElse(row.getLeaderUserIds(), List.of());
    }

    /**
     * 取主部门负责人；本人就是负责人时，沿上级部门向上取第一个有有效负责人的部门；
     * 需要向上的人按层一起推进，每层只查一次上级部门、负责人和有效成员
     *
     * @param tenantId       租户 ID；平台工作区为 null
     * @param primaryDeptIds 用户到主部门 ID
     * @param visited        已经出现过的用户
     * @return {@link Map} 用户到有效负责人；找不到时为空列表或不出现
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private Map<Long, List<Long>> mapPrincipalLeaders(Long tenantId, Map<Long, Long> primaryDeptIds, Set<Long> visited) {
        if (primaryDeptIds.isEmpty()) {
            return Map.of();
        }

        // 1. 本人不是主部门负责人的，主部门的有效负责人就是上级；本人是负责人的留到下一步向上找
        Map<Long, List<Long>> principals = sysUserDeptRepository.findPrincipalUserIdsByDeptIds(tenantId,
            new HashSet<>(primaryDeptIds.values()));
        Map<Long, List<Long>> candidates = new HashMap<>();
        Map<Long, Long> climbing = new HashMap<>();
        primaryDeptIds.forEach((person, deptId) -> {
            List<Long> deptPrincipals = principals.getOrDefault(deptId, List.of());
            if (deptPrincipals.contains(person)) {
                climbing.put(person, deptId);
            } else {
                candidates.put(person, deptPrincipals);
            }
        });
        Map<Long, List<Long>> result = new HashMap<>(filterActive(tenantId, candidates, visited));

        // 2. 沿上级部门逐层向上，找到有效负责人的人不再继续查询
        for (int depth = 0; depth < MAX_DEPT_LEVELS && !climbing.isEmpty(); depth++) {
            Map<Long, Long> parents = sysDeptRepository.findParentIdMapByIds(new HashSet<>(climbing.values()));
            climbing.replaceAll((_, deptId) -> parents.get(deptId));
            climbing.values().removeIf(Objects::isNull);
            Map<Long, List<Long>> above = sysUserDeptRepository.findPrincipalUserIdsByDeptIds(tenantId,
                new HashSet<>(climbing.values()));
            Map<Long, List<Long>> aboveCandidates = new HashMap<>();
            climbing.forEach((person, deptId) -> aboveCandidates.put(person, above.getOrDefault(deptId, List.of())));
            filterActive(tenantId, aboveCandidates, visited).forEach((person, leaders) -> {
                if (leaders.isEmpty()) {
                    return;
                }

                result.put(person, leaders);
                climbing.remove(person);
            });
        }
        return result;
    }

    /**
     * 只保留仍是工作区有效成员、且没有出现过的用户，所有人的候选一次校验
     *
     * @param tenantId   租户 ID；平台工作区为 null
     * @param candidates 用户到候选上级
     * @param visited    已经出现过的用户
     * @return {@link Map} 用户到有效上级，保持候选顺序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private Map<Long, List<Long>> filterActive(Long tenantId, Map<Long, List<Long>> candidates, Set<Long> visited) {
        Set<Long> userIds = candidates.values().stream().flatMap(List::stream).collect(Collectors.toSet());
        Set<Long> activeIds = userIds.isEmpty() ? Set.of()
            : new HashSet<>(sysUserRepository.findActiveWorkspaceMemberIds(tenantId, userIds));
        Map<Long, List<Long>> result = new HashMap<>();
        candidates.forEach((person, userIdsOfPerson) -> result.put(person, userIdsOfPerson.stream()
            .filter(id -> activeIds.contains(id) && !visited.contains(id)).toList()));
        return result;
    }
}
