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

import cn.zclabs.panova.common.enums.ReceiverRange;
import cn.zclabs.panova.common.enums.ReceiverRuleType;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.modules.system.api.message.receiver.dto.ReceiverRuleCriteriaDTO;
import cn.zclabs.panova.modules.system.api.org.SysDirectLeaderApi;
import cn.zclabs.panova.modules.system.controller.vo.user.dept.SysUserDeptVO;
import cn.zclabs.panova.modules.system.domain.enums.ReceiverRuleSkip;
import cn.zclabs.panova.modules.system.domain.model.DeptLeaderSearch;
import cn.zclabs.panova.modules.system.domain.model.ReceiverRuleBasis;
import cn.zclabs.panova.modules.system.domain.model.ReceiverRuleUsers;
import cn.zclabs.panova.modules.system.domain.repository.*;
import com.google.common.collect.Lists;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * 按接收人规则计算内部用户，消息中心的接收人和工作流的审批人、抄送人共用这一份实现
 * <p>
 * 外部联系人、固定外部地址和扩展接收人不在此处理，由消息中心负责
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
@Service
@RequiredArgsConstructor
public class SysReceiverRuleService {

    /**
     * 同类规则合并后分批查询，避免超过数据库的绑定参数上限
     */
    private static final int REFERENCE_BATCH_SIZE = 10_000;

    private final SysDeptRepository sysDeptRepository;
    private final SysOrgRepository sysOrgRepository;
    private final SysPositionRepository sysPositionRepository;
    private final SysRoleRepository sysRoleRepository;
    private final SysUserDeptRepository sysUserDeptRepository;
    private final SysUserOrgRepository sysUserOrgRepository;
    private final SysUserPositionRepository sysUserPositionRepository;
    private final SysUserRepository sysUserRepository;

    private final SysDirectLeaderApi sysDirectLeaderApi;

    /**
     * 计算规则命中的用户：包含的并集减去排除的并集，只保留工作区的有效成员；
     * 规则之间按列表顺序，同一个人出现多次时保留第一次出现的位置
     *
     * @param basis 工作区、人员基准和单据所属组织部门
     * @param rules 规则
     * @return {@link List} 用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public List<Long> listUserIds(ReceiverRuleBasis basis, List<ReceiverRuleCriteriaDTO> rules) {
        Set<Long> included = new LinkedHashSet<>();
        Set<Long> excluded = new HashSet<>();

        // 1. 逐条计算，包含和排除分别累计；跳过的规则不产生结果
        for (ReceiverRuleCriteriaDTO rule : rules) {
            (rule.excluded() ? excluded : included).addAll(listRuleUsers(basis, rule).userIds());
        }

        // 2. 包含减去排除，再只保留工作区的有效成员
        included.removeAll(excluded);
        return listActiveMembers(basis.tenantId(), included);
    }

    /**
     * 判断指定用户是否满足规则，与 {@link #listUserIds} 采用相同规则：被某条包含规则命中、没有被排除规则命中，且是工作区的有效成员
     * <p>
     * 包含规则命中一条即停，排除规则只在命中后检查，不汇总全部命中的用户，也不对整个结果筛选成员
     *
     * @param basis  工作区、人员基准和单据所属组织部门
     * @param rules  规则
     * @param userId 用户 ID
     * @return {@code true} 命中
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public boolean containsUser(ReceiverRuleBasis basis, List<ReceiverRuleCriteriaDTO> rules, Long userId) {
        return matchesRules(rules, rule -> listRuleUsers(basis, rule).userIds().contains(userId))
            && !listActiveMembers(basis.tenantId(), List.of(userId)).isEmpty();
    }

    /**
     * 至少一条包含规则命中，且没有排除规则命中
     *
     * @param rules   规则
     * @param matches 当前用户是否命中单条规则
     * @return {@code true} 规则允许该用户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    static boolean matchesRules(List<ReceiverRuleCriteriaDTO> rules, Predicate<ReceiverRuleCriteriaDTO> matches) {
        return rules.stream().filter(rule -> !rule.excluded()).anyMatch(matches)
            && rules.stream().filter(ReceiverRuleCriteriaDTO::excluded).noneMatch(matches);
    }

    /**
     * 按原顺序只保留工作区的有效成员
     *
     * @param tenantId 租户 ID，平台为空
     * @param userIds  用户 ID，按命中顺序排列
     * @return {@link List} 有效成员的用户 ID，顺序不变
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public List<Long> listActiveMembers(Long tenantId, Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return List.of();
        }
        Set<Long> members = new HashSet<>(sysUserRepository.findActiveWorkspaceMemberIds(tenantId, userIds));
        return userIds.stream().filter(members::contains).toList();
    }

    /**
     * 计算一条规则命中的用户，尚未按工作区成员筛选
     * <p>
     * 指定用户按选择顺序，其他按用户 ID 升序；引用的角色、岗位、部门或组织失效时整条规则跳过，
     * 已离开工作区的指定用户在最后筛选成员时去掉
     *
     * @param basis 工作区、人员基准和单据所属组织部门
     * @param rule  规则
     * @return {@link ReceiverRuleUsers} 命中的用户；跳过时带上原因
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public ReceiverRuleUsers listRuleUsers(ReceiverRuleBasis basis, ReceiverRuleCriteriaDTO rule) {
        // 1. 无法识别的类型或已失效的角色等引用不参与计算
        ReceiverRuleType type = rule.type();
        if (type == null) {
            return ReceiverRuleUsers.skipped(ReceiverRuleSkip.UNSUPPORTED);
        }
        if (type != ReceiverRuleType.USER && type.referencesIds()
            && !listInvalidReferences(basis.tenantId(), rule).isEmpty()) {
            return ReceiverRuleUsers.skipped(ReceiverRuleSkip.REFERENCE_INVALID);
        }

        // 2. 按规则类型查找人员，角色和岗位另按范围限定
        int level = rule.level();
        return switch (type) {
            case USER -> ReceiverRuleUsers.of(rule.ids());
            case ROLE -> limitRange(basis, rule, sysRoleRepository.findAllocatedUserIdsByRoleIds(rule.ids()));
            case POSITION -> limitRange(basis, rule, sysUserPositionRepository.findUserIdsByPositionIds(rule.ids()));
            case DEPT -> ReceiverRuleUsers.of(listDeptUsers(rule.ids(), rule.withChildren()));
            case ORG -> ReceiverRuleUsers.of(listOrgUsers(rule.ids(), rule.withChildren()));
            case RELATED -> fromBase(basis, rule, persons -> persons);
            case DEPT_LEADER -> fromBase(basis, rule, persons -> listDeptLeaders(basis.tenantId(), persons, level));
            case DIRECT_LEADER -> fromBase(basis, rule, persons -> persons.stream()
                .flatMap(userId -> sysDirectLeaderApi.getDirectLeaders(userId, basis.anchorDeptId(), level).userIds()
                    .stream())
                .toList());
            default -> ReceiverRuleUsers.skipped(ReceiverRuleSkip.UNSUPPORTED);
        };
    }

    /**
     * 找出规则中已失效的引用：用户已离开工作区，角色、岗位、部门或组织已删除、停用或不属于当前工作区
     *
     * @param tenantId 租户 ID，平台为 {@code null}
     * @param rule     规则
     * @return {@link List} 失效的 ID；规则不引用 ID 时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    public List<Long> listInvalidReferences(Long tenantId, ReceiverRuleCriteriaDTO rule) {
        if (rule.type() == null || !rule.type().referencesIds() || rule.ids().isEmpty()) {
            return List.of();
        }
        Set<Long> valid = validReferenceIds(tenantId, rule.type(), rule.ids());
        return rule.ids().stream().filter(id -> !valid.contains(id)).toList();
    }

    /**
     * 同一工作区按引用类型合并查询，再按原顺序返回每条规则的失效项
     *
     * @param tenantId 当前租户，平台为空
     * @param rules    规则列表
     * @return {@link List} 每条规则的失效 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    List<List<Long>> invalidReferencesByRule(Long tenantId, List<ReceiverRuleCriteriaDTO> rules) {
        Map<ReceiverRuleType, Set<Long>> byType = new EnumMap<>(ReceiverRuleType.class);
        for (ReceiverRuleCriteriaDTO rule : rules) {
            if (rule.type() != null && rule.type().referencesIds() && !rule.ids().isEmpty()) {
                byType.computeIfAbsent(rule.type(), _ -> new LinkedHashSet<>()).addAll(rule.ids());
            }
        }
        byType.replaceAll((type, ids) -> validReferenceIds(tenantId, type, List.copyOf(ids)));
        return rules.stream().map(rule -> {
            Set<Long> valid = byType.get(rule.type());
            return valid == null ? List.<Long>of() : rule.ids().stream().filter(id -> !valid.contains(id)).toList();
        }).toList();
    }

    /**
     * 查询当前工作区内仍有效的引用
     *
     * @param tenantId 当前租户
     * @param type     规则类型
     * @param ids      引用 ID
     * @return {@link Set} 有效 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private Set<Long> validReferenceIds(Long tenantId, ReceiverRuleType type, List<Long> ids) {
        Set<Long> valid = new HashSet<>();
        for (List<Long> batch : Lists.partition(ids, REFERENCE_BATCH_SIZE)) {
            valid.addAll(switch (type) {
                case USER -> sysUserRepository.findActiveWorkspaceMemberIds(tenantId, batch);
                case ROLE -> sysRoleRepository.findEnabledVOMapByIds(batch).keySet();
                case POSITION -> sysPositionRepository.findEnabledIdsByWorkspace(tenantId, batch);
                case DEPT -> sysDeptRepository.findEnabledIdsByWorkspace(tenantId, batch);
                case ORG -> sysOrgRepository.findEnabledIdsByWorkspace(tenantId, batch);
                default -> batch;
            });
        }
        return valid;
    }

    /**
     * 按人员基准计算命中的用户；基准没有传入时跳过
     *
     * @param basis  工作区、人员基准和单据所属组织部门
     * @param rule   规则
     * @param finder 由基准人得到命中用户
     * @return {@link ReceiverRuleUsers} 命中的用户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static ReceiverRuleUsers fromBase(ReceiverRuleBasis basis, ReceiverRuleCriteriaDTO rule,
                                              Function<List<Long>, List<Long>> finder) {
        List<Long> persons = listPersons(basis, rule.base());
        return persons.isEmpty() ? ReceiverRuleUsers.skipped(ReceiverRuleSkip.BASE_EMPTY)
            : ReceiverRuleUsers.of(finder.apply(persons));
    }

    /**
     * 取人员基准对应的用户，去掉空值和重复项
     *
     * @param basis 工作区、人员基准和单据所属组织部门
     * @param base  人员基准编码
     * @return {@link List} 用户 ID；没有传入时为空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private static List<Long> listPersons(ReceiverRuleBasis basis, String base) {
        if (base == null) {
            return List.of();
        }
        return basis.persons().getOrDefault(base, List.of()).stream().filter(Objects::nonNull).distinct().toList();
    }

    /**
     * 按范围限定筛选角色或岗位命中的用户；用户在范围内任一组织或部门有归属即视为命中
     *
     * @param basis 工作区、人员基准和单据所属组织部门
     * @param rule  规则
     * @param users 角色或岗位命中的用户，按用户 ID 升序
     * @return {@link ReceiverRuleUsers} 范围内的用户，顺序不变；缺少参照时跳过
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private ReceiverRuleUsers limitRange(ReceiverRuleBasis basis, ReceiverRuleCriteriaDTO rule, Collection<Long> users) {
        ReceiverRange range = rule.range();
        if (range == null || users.isEmpty()) {
            return ReceiverRuleUsers.of(users);
        }
        List<Long> roots = listRangeRoots(basis, rule, range);
        if (roots.isEmpty()) {
            return ReceiverRuleUsers.skipped(ReceiverRuleSkip.RANGE_MISSING);
        }
        Set<Long> inRange = new HashSet<>(range.byOrg() ? listOrgUsers(roots, range.includeChildren())
            : listDeptUsers(roots, range.includeChildren()));
        return ReceiverRuleUsers.of(users.stream().filter(inRange::contains).toList());
    }

    /**
     * 范围的起点：参照为单据时取单据所属组织或部门；参照为人员基准时取这些人在工作区的主组织或主部门
     *
     * @param basis 工作区、人员基准和单据所属组织部门
     * @param rule  规则
     * @param range 范围
     * @return {@link List} 组织或部门 ID；缺少参照时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private List<Long> listRangeRoots(ReceiverRuleBasis basis, ReceiverRuleCriteriaDTO rule, ReceiverRange range) {
        Long tenantId = basis.tenantId();
        if (ReceiverRange.BASE_DOCUMENT.equals(rule.rangeBase())) {
            Long anchor = range.byOrg() ? basis.anchorOrgId() : basis.anchorDeptId();
            if (anchor == null) {
                return List.of();
            }
            return range.byOrg() ? sysOrgRepository.findEnabledIdsByWorkspace(tenantId, List.of(anchor))
                : sysDeptRepository.findEnabledIdsByWorkspace(tenantId, List.of(anchor));
        }

        List<Long> persons = listPersons(basis, rule.rangeBase());
        if (range.byOrg()) {
            return sysUserOrgRepository.findPrimaryOrgIdsByUserIds(tenantId, persons);
        }
        return persons.isEmpty() ? List.of()
            : sysUserDeptRepository.findPrimaryRowsByUserIds(tenantId, persons).stream().map(SysUserDeptVO::getDeptId)
            .distinct().toList();
    }

    /**
     * 部门及其下级部门（可选）中的用户，只算启用的部门
     *
     * @param deptIds      部门 ID
     * @param withChildren 是否包含下级部门
     * @return {@link List} 用户 ID，按 ID 升序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private List<Long> listDeptUsers(Collection<Long> deptIds, boolean withChildren) {
        return sysUserDeptRepository.findUserIdsByDeptIds(
            sysDeptRepository.findEnabledSubtreeIds(deptIds, true, withChildren));
    }

    /**
     * 组织及其下级组织（可选）中的用户，只算启用的组织
     *
     * @param orgIds       组织 ID
     * @param withChildren 是否包含下级组织
     * @return {@link List} 用户 ID，按 ID 升序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private List<Long> listOrgUsers(Collection<Long> orgIds, boolean withChildren) {
        return sysUserOrgRepository.findUserIdsByOrgIds(
            sysOrgRepository.findEnabledSubtreeIds(orgIds, true, withChildren));
    }

    /**
     * 从基准人的主部门向上逐层查找负责人，本人是负责人时从上级开始；
     * 无有效负责人的层级跳过，同一基准人下负责人不重复，各基准人按层批量推进
     *
     * @param tenantId 租户 ID，平台为 {@code null}
     * @param persons  基准人
     * @param level    向上级数
     * @return {@link List} 各基准人第 {@code level} 级的负责人，按基准人顺序合并；找不到时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-12
     */
    private List<Long> listDeptLeaders(Long tenantId, List<Long> persons, int level) {
        if (persons.isEmpty()) {
            return List.of();
        }

        // 1. 一次取出所有基准人的主部门；本人是负责人时改从上级部门开始
        Map<Long, SysUserDeptVO> primaries = sysUserDeptRepository.findPrimaryRowsByUserIds(tenantId, persons).stream()
            .collect(Collectors.toMap(SysUserDeptVO::getUserId, Function.identity()));
        Map<Long, Long> startParents = sysDeptRepository.findParentIdMapByIds(primaries.values().stream()
            .filter(row -> FlagUtils.isTrue(row.getPrincipalFlag())).map(SysUserDeptVO::getDeptId).toList());
        List<DeptLeaderSearch> searches = persons.stream().filter(primaries::containsKey)
            .map(person -> new DeptLeaderSearch(person, level)).toList();
        List<DeptLeaderSearch> pending = searches.stream().filter(search -> {
            SysUserDeptVO primary = primaries.get(search.userId());
            Long deptId = primary.getDeptId();
            return search.moveTo(FlagUtils.isTrue(primary.getPrincipalFlag()) ? startParents.get(deptId) : deptId);
        }).toList();

        // 2. 每层批量查询有效负责人，各基准人分别判断是否已达到目标级数
        while (!pending.isEmpty()) {
            Set<Long> deptIds = pending.stream().map(DeptLeaderSearch::deptId).collect(Collectors.toSet());
            Map<Long, List<Long>> principals = sysUserDeptRepository.findPrincipalUserIdsByDeptIds(tenantId, deptIds);
            Set<Long> candidates = principals.values().stream().flatMap(List::stream).collect(Collectors.toSet());
            Set<Long> active = candidates.isEmpty() ? Set.of()
                : new HashSet<>(sysUserRepository.findActiveWorkspaceMemberIds(tenantId, candidates));
            List<DeptLeaderSearch> climbing = pending.stream().filter(search -> search.visit(
                    principals.getOrDefault(search.deptId(), List.of()).stream().filter(active::contains).toList()))
                .toList();

            // 只为尚未达到目标级数的人员查找上级部门
            Map<Long, Long> parents = sysDeptRepository.findParentIdMapByIds(
                climbing.stream().map(DeptLeaderSearch::deptId).distinct().toList());
            pending = climbing.stream().filter(search -> search.moveTo(parents.get(search.deptId()))).toList();
        }

        // 3. 按基准人的原始顺序汇总结果，没有找到负责人的不产生结果
        return searches.stream().flatMap(search -> search.leaders().stream()).toList();
    }
}
