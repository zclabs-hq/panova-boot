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
import cn.zclabs.panova.common.enums.ReceiverRuleType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.tree.FlatTreeBuilder;
import cn.zclabs.panova.modules.system.api.org.SysOrgAffiliationApi;
import cn.zclabs.panova.modules.system.api.org.dto.DeptOptionDTO;
import cn.zclabs.panova.modules.system.api.org.dto.MemberOptionDTO;
import cn.zclabs.panova.modules.system.application.assembler.SysUserAssembler;
import cn.zclabs.panova.modules.system.application.dto.dept.SysDeptQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.dept.SysDeptVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import cn.zclabs.panova.modules.system.controller.vo.user.dept.SysUserDeptVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUserPosition;
import cn.zclabs.panova.modules.system.domain.repository.*;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 组织和部门的归属校验，人员、组织、部门等名称和选人选项，供销售、工作流等业务模块调用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-06
 */
@Service
@RequiredArgsConstructor
public class SysOrgAffiliationApiService implements SysOrgAffiliationApi {

    private final SysDeptRepository sysDeptRepository;
    private final SysOrgRepository sysOrgRepository;
    private final SysPositionRepository sysPositionRepository;
    private final SysRoleRepository sysRoleRepository;
    private final SysUserDeptRepository sysUserDeptRepository;
    private final SysUserPositionRepository sysUserPositionRepository;
    private final SysUserRepository sysUserRepository;

    private final SysUserAssembler sysUserAssembler;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    @Override
    public void assertDeptInOrg(Long orgId, Long deptId) {
        if (orgId == null) {
            throw BizException.i18n("system.org.enabled.required");
        }
        if (sysOrgRepository.countEnabledByIds(List.of(orgId)) != 1) {
            throw BizException.i18n("system.org.enabled.required");
        }
        if (deptId == null) {
            throw BizException.i18n("system.dept.enabled.required");
        }
        if (!sysDeptRepository.existsEnabledByIdAndOrgId(deptId, orgId)) {
            throw BizException.i18n("system.dept.enabled.required");
        }
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-11-08
     */
    @Override
    public Set<Long> expandEnabledOrgIds(Collection<Long> rootIds, boolean includeChildren) {
        return sysOrgRepository.findEnabledSubtreeIds(rootIds, true, includeChildren);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-11-08
     */
    @Override
    public int countOrgs(Collection<Long> orgIds) {
        return sysOrgRepository.countByIds(orgIds);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-03
     */
    @Override
    public Map<Long, String> mapOrgNames(Collection<Long> orgIds) {
        return sysOrgRepository.findNameMapByIds(UserContextHolder.tenantId(), orgIds);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-03
     */
    @Override
    public Map<Long, String> mapDeptNames(Collection<Long> deptIds) {
        return sysDeptRepository.findNameMapByIds(UserContextHolder.tenantId(), deptIds);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-03
     */
    @Override
    public Map<Long, String> mapDisplayNames(Collection<Long> userIds) {
        List<Long> ids = distinctIds(userIds);
        if (ids.isEmpty()) {
            return Map.of();
        }
        return sysUserRepository.findVOMapByIds(ids).values().stream()
            .collect(Collectors.toMap(SysUserVO::getId, SysOrgAffiliationApiService::displayName));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-03
     */
    @Override
    public Map<Long, String> mapPrimaryPositionNames(Collection<Long> userIds) {
        List<Long> ids = distinctIds(userIds);
        if (ids.isEmpty()) {
            return Map.of();
        }
        // 1. 主岗位按部门设置，先取主部门下的，主部门没有时取部门 ID 最小的那个；成员可加入多个租户，按当前工作区取
        Long tenantId = UserContextHolder.tenantId();
        Map<Long, Long> primaryDeptIds = sysUserDeptRepository.findPrimaryRowsByUserIds(tenantId, ids).stream()
            .collect(Collectors.toMap(SysUserDeptVO::getUserId, SysUserDeptVO::getDeptId));
        Map<Long, Long> positionIds = new LinkedHashMap<>();
        for (SysUserPosition link : sysUserPositionRepository.findPrimaryByUserIds(tenantId, ids)) {
            if (link.getDeptId().equals(primaryDeptIds.get(link.getUserId()))) {
                positionIds.put(link.getUserId(), link.getPositionId());
            } else {
                positionIds.putIfAbsent(link.getUserId(), link.getPositionId());
            }
        }

        // 2. 换成岗位名称，岗位已删除的用户不在映射中
        Map<Long, String> names = sysPositionRepository.findNameMapByIds(tenantId, Set.copyOf(positionIds.values()));
        Map<Long, String> result = new LinkedHashMap<>();
        positionIds.forEach((userId, positionId) -> {
            String name = names.get(positionId);
            if (name != null) {
                result.put(userId, name);
            }
        });
        return result;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-03
     */
    @Override
    public Map<Long, String> mapReferenceNames(ReceiverRuleType type, Collection<Long> ids) {
        if (type == null || ObjectUtils.isEmpty(ids)) {
            return Map.of();
        }
        Long tenantId = UserContextHolder.tenantId();
        return switch (type) {
            case ROLE -> sysRoleRepository.findNameMapByIds(tenantId, ids);
            case POSITION -> sysPositionRepository.findNameMapByIds(tenantId, ids);
            case DEPT -> mapDeptNames(ids);
            case ORG -> mapOrgNames(ids);
            default -> Map.of();
        };
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-03
     */
    @Override
    public List<MemberOptionDTO> listMemberOptions(String keyword, Collection<Long> excludeUserIds, int limit) {
        if (limit <= 0) {
            return List.of();
        }
        // 1. 关键字、排除名单和条数上限都交给查询
        Long tenantId = UserContextHolder.tenantId();
        List<SysUserContextVO.LeaderCandidate> members = sysUserRepository.findMatchingWorkspaceMembers(tenantId,
            keyword, excludeUserIds, limit);
        if (members.isEmpty()) {
            return List.of();
        }

        // 2. 补主部门名称
        Map<Long, String> deptNames = sysUserDeptRepository.findPrimaryRowsByUserIds(tenantId,
                members.stream().map(SysUserContextVO.LeaderCandidate::getId).toList()).stream()
            .collect(Collectors.toMap(SysUserDeptVO::getUserId, SysUserDeptVO::getDeptName));
        return members.stream()
            .map(member -> sysUserAssembler.toMemberOption(member, deptNames.get(member.getId())))
            .toList();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-03
     */
    @Override
    public List<DeptOptionDTO> listDeptOptions() {
        SysDeptQueryDTO queryDTO = new SysDeptQueryDTO();
        queryDTO.setStatus(CommonStatus.ENABLED.getCode());
        List<SysDeptVO> deptRows = sysDeptRepository.findList(queryDTO);
        // 上级已停用时不在列表中，相应部门作为顶级节点返回
        Set<Long> ids = deptRows.stream().map(SysDeptVO::getId).collect(Collectors.toSet());
        return deptRows.stream()
            .map(dept -> new DeptOptionDTO(dept.getId(),
                ids.contains(dept.getParentId()) ? dept.getParentId() : FlatTreeBuilder.ROOT_PARENT_ID, dept.getName()))
            .toList();
    }

    /**
     * 用户展示名称：真实姓名优先，其次昵称，最后账号
     *
     * @param user 用户
     * @return {@link String} 展示名称；都为空时为空串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-10-03
     */
    private static String displayName(SysUserVO user) {
        return StringUtils.defaultString(
            StringUtils.firstNonBlank(user.getRealName(), user.getNickname(), user.getAccount()));
    }

    /**
     * 去掉空值并按原顺序去重，无有效 ID 时返回空列表
     *
     * @param rawIds 原始 ID 集合
     * @return {@link List} 去重后的非空 ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-11-22
     */
    private static List<Long> distinctIds(Collection<Long> rawIds) {
        if (ObjectUtils.isEmpty(rawIds)) {
            return List.of();
        }
        return rawIds.stream().filter(Objects::nonNull).distinct().toList();
    }
}
