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
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.scaffold.AbstractService;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.application.assembler.SysPositionAssembler;
import cn.zclabs.panova.modules.system.application.dto.position.SysPositionCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.position.SysPositionQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.position.SysPositionUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.position.SysPositionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysPosition;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysPositionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserPositionRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;

/**
 * 岗位应用服务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Service
@RequiredArgsConstructor
public class SysPositionService
    extends AbstractService<SysPosition, SysPositionVO, SysPositionQueryDTO, SysPositionCreateDTO, SysPositionUpdateDTO, SysPositionRepository> {

    private final SysDeptRepository sysDeptRepository;
    private final SysPositionRepository sysPositionRepository;
    private final SysUserPositionRepository sysUserPositionRepository;

    private final OperationLogRecorder operationLog;

    private final SysPositionAssembler sysPositionAssembler;

    private final SysDeptPositionService sysDeptPositionService;
    private final SysPositionRoleService sysPositionRoleService;

    private final UserContextCache userContextCache;

    @Override
    protected SysPositionRepository repository() {
        return sysPositionRepository;
    }

    @Override
    protected SysPositionAssembler assembler() {
        return sysPositionAssembler;
    }

    /**
     * 创建岗位并记录创建操作
     *
     * @param createDTO 岗位资料
     * @return {@link Long} 岗位 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @BizTransactional
    public Long create(SysPositionCreateDTO createDTO) {
        Long id = super.create(createDTO);
        operationLog.create(id, createDTO.getCode())
            .record("system.operation.position.create");
        return id;
    }

    /**
     * 更新岗位；名称、编码和状态都会出现在已绑定用户的上下文里，提交后递增结构版本
     * <p>
     * 停用的岗位不再带来角色，启停状态变化时还要清理岗位用户的权限缓存，让角色随之增减
     *
     * @param updateDTO 更新请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @BizTransactional
    public void update(SysPositionUpdateDTO updateDTO) {
        // 1. 记下更新前的状态，用于判断岗位带来的角色是否随之失效或恢复
        SysPosition before = sysPositionRepository.findById(updateDTO.getId());
        if (before == null) {
            throw BizException.i18n("common.row.not-accessible");
        }
        VersionChecks.assertUpdated(sysPositionRepository.update(toUpdateEntity(updateDTO)));
        Long tenantId = UserContextHolder.tenantId();
        AfterCommitAction.run(() -> userContextCache.bumpStructureVersion(tenantId));

        // 2. 启停状态有变化时，事务内先查岗位用户，提交后再清权限缓存
        if (updateDTO.getStatus() != null && !updateDTO.getStatus().equals(before.getStatus())) {
            List<Long> affectedUserIds = List.copyOf(sysUserPositionRepository.findUserIdsByPositionIds(List.of(updateDTO.getId())));
            AfterCommitAction.run(() -> userContextCache.evict(affectedUserIds, tenantId));
        }
        operationLog.update(updateDTO.getId(), before.getCode())
            .record("system.operation.position.update");
    }

    /**
     * 批量删除岗位：先级联清理岗位-角色配置关联，再删除岗位主数据
     *
     * @param ids 岗位 ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void remove(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return;
        }
        // 1. 校验删除前置条件，岗位被用户引用时禁止删除
        assertRemoveAllowed(ids);

        // 2. 先记录受影响部门并级联清理岗位-角色、部门-岗位配置关联，再删除岗位主数据（先清引用再清主表）
        List<Long> affectedDeptIds = sysDeptPositionService.listDeptIdsByPositionIds(ids);
        sysPositionRoleService.removeByPositionIds(ids);
        sysDeptPositionService.removeByPositionIds(ids);
        Long tenantId = UserContextHolder.tenantId();
        VersionChecks.assertUpdated(sysDeptRepository.incrementVersions(affectedDeptIds, tenantId));
        List<SysPosition> removed = sysPositionRepository.findByIds(ids);
        sysPositionRepository.removeByIds(List.copyOf(ids));
        removed.forEach(position -> operationLog.delete(position.getId(), position.getCode())
            .record("system.operation.position.remove"));
        AfterCommitAction.run(() -> userContextCache.bumpStructureVersion(tenantId));
    }

    /**
     * 岗位删除前置校验：岗位被用户引用（存在用户-岗位关联）时禁止删除
     *
     * @param ids 待删除岗位 ID 集合
     * @throws BizException 岗位仍被用户引用时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void assertRemoveAllowed(Collection<Long> ids) {
        if (sysPositionRepository.existsUserReferenceByPositionIds(ids)) {
            throw BizException.i18n("system.position.delete.has-user");
        }
    }

    /**
     * 查询全部岗位列表
     *
     * @return {@link List} 岗位返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public List<SysPositionVO> listAll() {
        return sysPositionRepository.findAll();
    }
}
