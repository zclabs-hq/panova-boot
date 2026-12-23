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
import cn.zclabs.panova.modules.system.application.assembler.SysDeptPositionAssembler;
import cn.zclabs.panova.modules.system.application.dto.dept.position.SysDeptPositionCreateDTO;
import cn.zclabs.panova.modules.system.controller.vo.dept.SysDeptTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.dept.position.SysDeptPositionListVO;
import cn.zclabs.panova.modules.system.controller.vo.dept.position.SysDeptPositionVO;
import cn.zclabs.panova.modules.system.controller.vo.position.SysPositionVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import cn.zclabs.panova.modules.system.domain.entity.SysDept;
import cn.zclabs.panova.modules.system.domain.entity.SysDeptPosition;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptPositionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysPositionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 部门岗位关联应用服务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Service
@RequiredArgsConstructor
public class SysDeptPositionService {

    private final SysDeptPositionRepository sysDeptPositionRepository;
    private final SysDeptRepository sysDeptRepository;
    private final SysPositionRepository sysPositionRepository;

    private final OperationLogRecorder operationLog;

    private final SysDeptPositionAssembler sysDeptPositionAssembler;

    /**
     * 查询部门的岗位关联
     *
     * @param deptId 部门ID
     * @return {@link SysDeptPositionListVO} 部门岗位关联列表及部门版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public SysDeptPositionListVO listByDeptId(Long deptId) {
        SysDept dept = requireDept(deptId);
        return new SysDeptPositionListVO(sysDeptPositionRepository.findVOByDeptId(deptId), dept.getVersion());
    }

    /**
     * 按部门树构建用户上下文岗位选项
     *
     * @param deptTree 部门树
     * @return {@link List} 岗位选项列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public List<SysUserContextVO.PositionOption> listContextPositionOptions(List<SysDeptTreeVO> deptTree) {
        // 1. 从部门树提取部门与所属组织的映射，没有可选部门时直接返回
        Map<Long, Long> deptOrgMap = buildDeptOrgMap(deptTree);
        if (deptOrgMap.isEmpty()) {
            return List.of();
        }

        // 2. 查询这些部门关联的岗位，没有关联时直接返回
        List<SysDeptPositionVO> deptPositions = sysDeptPositionRepository.findVOByDeptIds(deptOrgMap.keySet());
        if (deptPositions.isEmpty()) {
            return List.of();
        }

        // 3. 批量读取已关联岗位的名称和编码，避免加载整个岗位表
        Set<Long> positionIds = deptPositions.stream().map(SysDeptPositionVO::getPositionId)
            .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, SysPositionVO> positionMap = sysPositionRepository.findUniqueVOMapByIds(positionIds);

        // 4. 生成带部门和组织 ID 的岗位选项，跳过已不存在的岗位
        return deptPositions.stream().filter(deptPosition -> positionMap.containsKey(deptPosition.getPositionId()))
            .map(deptPosition -> {
                SysPositionVO position = positionMap.get(deptPosition.getPositionId());
                return sysDeptPositionAssembler.toPositionOption(position, deptOrgMap.get(deptPosition.getDeptId()),
                    deptPosition.getDeptId());
            }).toList();
    }

    /**
     * 分配部门岗位关联
     *
     * @param createDTO 包含 deptId、version 和 positionIds 的请求对象
     * @return {@link Integer} 保存后的部门版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public Integer assign(SysDeptPositionCreateDTO createDTO) {
        Long deptId = createDTO.getDeptId();

        // 1. 前置校验，部门必须存在且版本匹配
        SysDept dept = requireDept(deptId);
        int expectedVersion = VersionChecks.assertMatches(dept.getVersion(), createDTO.getVersion());

        // 2. 校验提交的岗位存在且不重复
        List<Long> positionIds = Objects.requireNonNullElse(createDTO.getPositionIds(), List.of());
        validatePositions(positionIds);

        // 3. 比较本次提交的岗位与数据库中已有的岗位，无变化直接返回当前版本
        Set<Long> desiredPositionIds = new LinkedHashSet<>(positionIds);
        Set<Long> existingPositionIds = sysDeptPositionRepository.findByDeptId(deptId).stream()
            .map(SysDeptPosition::getPositionId).collect(Collectors.toCollection(LinkedHashSet::new));
        if (existingPositionIds.equals(desiredPositionIds)) {
            return dept.getVersion();
        }

        // 4. 先按预期版本推进部门版本，再按差异新增或删除关联
        Long tenantId = UserContextHolder.session().isPlatform() ? null : UserContextHolder.tenantId();
        VersionChecks.assertUpdated(sysDeptRepository.incrementVersion(deptId, tenantId, expectedVersion));

        CollectionUtils.handleDifference(existingPositionIds, desiredPositionIds, (addSet, removeSet) -> {
            if (!removeSet.isEmpty()) {
                sysDeptPositionRepository.removeByDeptIdAndPositionIds(deptId, removeSet);
            }

            if (addSet.isEmpty()) {
                return;
            }

            List<SysDeptPosition> deptPositions = addSet.stream()
                .map(positionId -> SysDeptPosition.of(deptId, positionId)).toList();
            sysDeptPositionRepository.saveAll(deptPositions);
        });
        operationLog.update(deptId, null)
            .record("system.operation.department.positions");
        return expectedVersion + 1;
    }

    /**
     * 删除指定部门集合的全部岗位关联，供删除部门时级联清理，避免残留部门-岗位配置
     *
     * @param deptIds 部门 ID 集合；为空时不处理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public void removeByDeptIds(Collection<Long> deptIds) {
        sysDeptPositionRepository.removeByDeptIds(deptIds);
    }

    /**
     * 按岗位 ID 集合查询受影响的部门 ID 列表
     *
     * @param positionIds 岗位 ID 集合
     * @return {@link List} 关联的部门 ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public List<Long> listDeptIdsByPositionIds(Collection<Long> positionIds) {
        return sysDeptPositionRepository.findDeptIdsByPositionIds(positionIds);
    }

    /**
     * 删除指定岗位集合的全部部门关联，供删除岗位时级联清理，避免残留部门-岗位配置
     *
     * @param positionIds 岗位 ID 集合；为空时不处理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public void removeByPositionIds(Collection<Long> positionIds) {
        sysDeptPositionRepository.removeByPositionIds(positionIds);
    }

    /**
     * 构建部门与所属组织的映射
     *
     * @param deptTree 部门树
     * @return {@link Map} key 为部门 ID，value 为组织 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private Map<Long, Long> buildDeptOrgMap(List<SysDeptTreeVO> deptTree) {
        Map<Long, Long> deptOrgMap = new LinkedHashMap<>();
        Objects.requireNonNullElse(deptTree, List.<SysDeptTreeVO>of())
            .forEach(node -> flattenDeptOrgMap(node, deptOrgMap));
        return deptOrgMap;
    }

    /**
     * 展开部门树并记录部门所属组织
     *
     * @param node       当前部门节点
     * @param deptOrgMap 部门组织映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void flattenDeptOrgMap(SysDeptTreeVO node, Map<Long, Long> deptOrgMap) {
        if (node == null) {
            return;
        }
        deptOrgMap.put(node.getId(), node.getOrgId());
        Objects.requireNonNullElse(node.getChildren(), List.<SysDeptTreeVO>of())
            .forEach(child -> flattenDeptOrgMap(child, deptOrgMap));
    }

    /**
     * 校验部门是否存在
     *
     * @param deptId 部门 ID
     * @return {@link SysDept} 部门实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private SysDept requireDept(Long deptId) {
        SysDept dept = sysDeptRepository.findById(deptId);
        if (dept == null) {
            throw BizException.i18n("system.user-dept.dept.invalid");
        }
        return dept;
    }

    /**
     * 校验岗位配置是否有效
     *
     * @param positionIds 岗位 ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void validatePositions(List<Long> positionIds) {
        if (positionIds.isEmpty()) {
            return;
        }
        // 去重后数量变少，说明请求里有重复岗位
        Set<Long> distinctIds = new LinkedHashSet<>(positionIds);
        if (distinctIds.size() != positionIds.size()) {
            throw BizException.i18n("system.dept-position.duplicate");
        }
        // 查出数量与请求数量不一致，说明存在无效岗位 ID
        if (sysPositionRepository.findByIds(distinctIds).size() != distinctIds.size()) {
            throw BizException.i18n("system.user-position.position.invalid");
        }
    }
}
