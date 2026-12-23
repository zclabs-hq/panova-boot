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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserContextUpdateDTO;
import cn.zclabs.panova.modules.system.application.guard.UserGuard;
import cn.zclabs.panova.modules.system.controller.vo.user.position.SysUserPositionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUserPosition;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptPositionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysPositionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserPositionRepository;
import com.google.common.collect.ImmutableSetMultimap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 用户岗位关联应用服务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Service
@RequiredArgsConstructor
public class SysUserPositionService {

    /**
     * 管理端查询任意用户岗位关系的权限标识
     *
     * @since 1.0.0 - 2026-02-15
     */
    public static final String LIST_PERMISSION = "sys:user:position:list";

    private final SysDeptPositionRepository sysDeptPositionRepository;
    private final SysPositionRepository sysPositionRepository;
    private final SysUserPositionRepository sysUserPositionRepository;

    private final UserGuard userGuard;

    /**
     * 查询用户关联的全部岗位，并返回岗位名称等展示信息
     * 供用户编辑和代入前的缓存准备读取目标用户资料，本方法不校验调用方身份，权限由各自的业务入口检查
     *
     * @param userId 用户ID
     * @return {@link List} 岗位关联返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public List<SysUserPositionVO> listByUserId(Long userId) {
        return sysUserPositionRepository.findVOByUserId(userId);
    }

    /**
     * 按当前登录身份查询用户岗位关系，供岗位关系接口使用
     * 本人可读；读取其他用户需要 {@link #LIST_PERMISSION}；内部组装上下文必须走 {@link #listByUserId(Long)}
     *
     * @param userId 用户 ID
     * @return {@link List} 岗位关联返回对象列表
     * @throws BizException 当前用户既不是目标用户、也没有管理端列表权限时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public List<SysUserPositionVO> listVisibleByUserId(Long userId) {
        userGuard.assertSelfOrPermission(userId, LIST_PERMISSION, "岗位关系");
        return listByUserId(userId);
    }

    /**
     * 设置用户在指定部门的主岗位
     *
     * @param userId     用户ID
     * @param positionId 目标岗位ID
     * @param deptId     部门ID，主岗位唯一性按 (userId, deptId) 维度
     * @return {@code boolean} 主岗位标记实际变更时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    boolean updatePrimaryPosition(Long userId, Long positionId, Long deptId) {
        // 1. 先确认用户在这个部门下确实关联了这个岗位，没关联就不能设成主岗
        List<SysUserPosition> userPositions = sysUserPositionRepository.findByUserId(userId);
        boolean exists = userPositions.stream()
            .anyMatch(p -> p.getPositionId().equals(positionId) && Objects.equals(p.getDeptId(), deptId));
        if (!exists) {
            throw BizException.i18n("system.user-position.not-linked");
        }

        if (userPositions.stream().anyMatch(position -> position.getPositionId().equals(positionId)
            && Objects.equals(position.getDeptId(), deptId) && FlagUtils.isTrue(position.getPrimaryFlag()))) {
            return false;
        }

        // 2. 由调用方在同一事务内根据更新结果处理版本和缓存
        return sysUserPositionRepository.updatePrimaryPosition(userId, positionId, deptId);
    }

    /**
     * 绑定用户上下文岗位配置
     *
     * @param userId         用户 ID
     * @param bindings       岗位绑定项列表
     * @param allowedDeptIds 已选择部门 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @BizTransactional
    public void bindContext(Long userId, List<SysUserContextUpdateDTO.PositionBinding> bindings, Set<Long> allowedDeptIds) {
        List<SysUserContextUpdateDTO.PositionBinding> safeBindings = Objects.requireNonNullElse(bindings, List.of());
        List<SysUserPosition> userPositions = safeBindings.stream()
            .map(dto -> SysUserPosition.of(userId, dto.getPositionId(), dto.getDeptId(), dto.getPrimaryFlag()))
            .toList();
        validateBindings(userPositions, allowedDeptIds);
        sysUserPositionRepository.removeByUserId(userId);
        if (userPositions.isEmpty()) {
            return;
        }

        sysUserPositionRepository.saveAll(userPositions);
    }

    /**
     * 校验用户的岗位绑定是否合法：部门在允许范围内、同一部门岗位不重复、岗位真实存在、
     * 岗位隶属其部门、每个部门有且仅有一个主岗位
     *
     * @param bindings       岗位绑定项列表
     * @param allowedDeptIds 已选择部门 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void validateBindings(List<SysUserPosition> bindings, Set<Long> allowedDeptIds) {
        // 1. 绑定岗位为空，无需校验，直接返回
        if (bindings.isEmpty()) {
            return;
        }

        // 2. 校验岗位的前提是已选定部门，部门为空时无法继续
        if (allowedDeptIds.isEmpty()) {
            throw BizException.i18n("system.user-position.dept.required");
        }

        // 3. 遍历所有绑定，同时准备后续检查需要的数据，部门范围、重复岗位和各部门的主岗位数量
        // pairKeys 检测同一部门下岗位是否重复（key 为 岗位ID:部门ID）
        Set<String> pairKeys = new HashSet<>();
        // positionIds 收集本次涉及的所有岗位 ID，后续一次性批量校验存在性
        Set<Long> positionIds = new HashSet<>();
        // primaryCountByDept 统计每个部门的主岗位数量，用于最终校验是否恰好为一个
        Map<Long, Integer> primaryCountByDept = new HashMap<>();

        for (SysUserPosition binding : bindings) {
            // 绑定项所属部门必须在已选定的部门范围内
            if (!allowedDeptIds.contains(binding.getDeptId())) {
                throw BizException.i18n("system.user-position.dept.mismatch");
            }
            // 同一部门下同一岗位只能配置一次，集合中已有该岗位时视为重复配置
            if (!pairKeys.add(binding.getPositionId() + Chars.COLON + binding.getDeptId())) {
                throw BizException.i18n("system.user-position.duplicate");
            }
            positionIds.add(binding.getPositionId());

            // 统计该部门主岗位数量，先初始化计数，是主岗位则加一
            primaryCountByDept.putIfAbsent(binding.getDeptId(), 0);
            if (FlagUtils.isTrue(binding.getPrimaryFlag())) {
                primaryCountByDept.merge(binding.getDeptId(), 1, Integer::sum);
            }
        }

        // 4. 批量校验岗位存在性，查出数量与请求数量不一致，说明存在无效岗位 ID
        if (sysPositionRepository.countByIds(positionIds) != positionIds.size()) {
            throw BizException.i18n("system.user-position.position.invalid");
        }

        // 5. 校验岗位隶属其部门，一次性加载「部门-岗位」关系到内存，避免在循环中逐条查询（N+1）
        Set<Long> deptIds = bindings.stream().map(SysUserPosition::getDeptId).collect(Collectors.toSet());
        ImmutableSetMultimap<Long, Long> positionIdsByDept =
            sysDeptPositionRepository.findPositionIdsByDeptIds(deptIds);
        boolean everyBindingWithinDept = bindings.stream()
            .allMatch(binding -> positionIdsByDept.get(binding.getDeptId()).contains(binding.getPositionId()));
        if (!everyBindingWithinDept) {
            throw BizException.i18n("system.user-position.dept-belong.mismatch");
        }

        // 6. 每个部门的主岗位数量必须恰好为 1，多一个或少一个都不允许
        boolean everyDeptHasSinglePrimary = primaryCountByDept.values().stream().allMatch(count -> count == 1);
        if (!everyDeptHasSinglePrimary) {
            throw BizException.i18n("system.user-position.primary.required");
        }
    }
}
