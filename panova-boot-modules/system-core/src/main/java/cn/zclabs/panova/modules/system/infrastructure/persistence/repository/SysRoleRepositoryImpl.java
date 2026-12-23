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

package cn.zclabs.panova.modules.system.infrastructure.persistence.repository;

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.persistence.mybatis.QueryConditions;
import cn.zclabs.panova.infrastructure.persistence.mybatis.UpdateConditions;
import cn.zclabs.panova.infrastructure.persistence.repository.AbstractRepositoryImpl;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.application.assembler.SysRoleAssembler;
import cn.zclabs.panova.modules.system.application.dto.role.SysRoleQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRole;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleRepository;
import cn.zclabs.panova.modules.system.domain.valueobject.SysRoleOwnership;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysRoleDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysRoleMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Repository;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 角色仓储实现
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Repository
@RequiredArgsConstructor
public class SysRoleRepositoryImpl
    extends AbstractRepositoryImpl<SysRole, SysRoleVO, SysRoleQueryDTO, SysRoleDO, SysRoleMapper> implements SysRoleRepository {

    private final SysRoleMapper sysRoleMapper;

    private final SysRoleAssembler sysRoleAssembler;

    @Override
    protected SysRoleMapper mapper() {
        return sysRoleMapper;
    }

    @Override
    protected SysRoleAssembler assembler() {
        return sysRoleAssembler;
    }

    @Override
    public SysRole findByCode(String code) {
        if (StringUtils.isBlank(code)) {
            return null;
        }
        LambdaQueryWrapper<SysRoleDO> wrapper = scopedWrapper();
        wrapper.eq(SysRoleDO::getCode, code);
        return sysRoleAssembler.toEntity(sysRoleMapper.selectOne(wrapper));
    }

    @Override
    public List<SysRoleVO> findAll() {
        LambdaQueryWrapper<SysRoleDO> wrapper = scopedWrapper();
        wrapper.orderByAsc(SysRoleDO::getSort);
        return findVOList(wrapper);
    }

    @Override
    public List<SysRoleVO> findAllByUserId(Long userId) {
        boolean platformContext = UserContextHolder.session().isPlatform();
        return sysRoleMapper.selectByUserId(userId, platformContext, false).stream()
            .map(sysRoleAssembler::toVO).toList();
    }

    @Override
    public List<SysRoleVO> findEnabledByUserId(Long userId) {
        boolean platformContext = UserContextHolder.session().isPlatform();
        return sysRoleMapper.selectByUserId(userId, platformContext, true).stream()
            .map(sysRoleAssembler::toVO).toList();
    }

    @Override
    public Map<Long, SysRoleVO> findEnabledVOMapByIds(Collection<Long> roleIds) {
        if (ObjectUtils.isEmpty(roleIds)) {
            return Map.of();
        }
        LambdaQueryWrapper<SysRoleDO> wrapper = scopedWrapper();
        wrapper.in(SysRoleDO::getId, roleIds).eq(SysRoleDO::getStatus, CommonStatus.ENABLED.getCode());
        return findVOList(wrapper).stream()
            .collect(Collectors.toMap(SysRoleVO::getId, Function.identity(), (existing, _) -> existing));
    }

    @Override
    public List<String> findCodesByUserId(Long userId) {
        boolean platformContext = UserContextHolder.session().isPlatform();
        return sysRoleMapper.selectCodesByUserId(userId, platformContext);
    }

    @Override
    public boolean existsPlatformRoleByUserId(Long userId) {
        return sysRoleMapper.selectExistsPlatformRoleByUserId(userId, RoleCode.COMMON_USER.getCode());
    }

    @Override
    public boolean existsEnabledPlatformRoleByUserId(Long userId) {
        return sysRoleMapper.selectExistsEnabledPlatformRoleByUserId(userId, RoleCode.COMMON_USER.getCode());
    }

    @Override
    public RPage<SysRoleVO> findPage(SysRoleQueryDTO queryDTO) {
        LambdaQueryWrapper<SysRoleDO> wrapper = QueryConditions.lambda(SysRoleDO.class)
            .like(SysRoleDO::getName, queryDTO.getName()).like(SysRoleDO::getCode, queryDTO.getCode())
            .eq(SysRoleDO::getStatus, queryDTO.getStatus()).orderByAsc(SysRoleDO::getSort).build();
        applyPlatformScope(wrapper);
        return findPage(queryDTO, wrapper);
    }

    @Override
    public Set<Long> findAllocatedUserIdsByRoleIds(Collection<Long> roleIds) {
        if (ObjectUtils.isEmpty(roleIds)) {
            return Set.of();
        }
        boolean platformContext = UserContextHolder.session().isPlatform();
        return new LinkedHashSet<>(sysRoleMapper.selectAllocatedUserIdsByRoleIds(roleIds, platformContext));
    }

    @Override
    public List<SysRoleOwnership> findOwnershipsByIds(Collection<Long> roleIds) {
        if (ObjectUtils.isEmpty(roleIds)) {
            return List.of();
        }
        LambdaQueryWrapper<SysRoleDO> wrapper = QueryConditions.lambda(SysRoleDO.class)
            .inAlways(SysRoleDO::getId, roleIds).build();
        wrapper.select(SysRoleDO::getId, SysRoleDO::getTenantId, SysRoleDO::getCode);
        return sysRoleMapper.selectList(wrapper).stream()
            .map(role -> new SysRoleOwnership(role.getId(), role.getTenantId(), role.getCode())).toList();
    }

    @Override
    public void saveTenantScopedRole(Long id, Long tenantId, String code, String name, String description,
                                     Integer builtin) {
        // 新建租户时明确写入 tenant_id、内置角色的默认顺序和状态，创建人等审计字段由 AuditFieldFillHandler 自动填写
        SysRoleDO dataObject = new SysRoleDO();
        dataObject.setId(id);
        dataObject.setTenantId(tenantId);
        dataObject.setName(name);
        dataObject.setCode(code);
        dataObject.setDescription(description);
        dataObject.setBuiltin(builtin);
        dataObject.setSort(0);
        dataObject.setStatus(CommonStatus.ENABLED.getCode());
        sysRoleMapper.insert(dataObject);
    }

    @Override
    public Long findEnabledIdByTenantIdAndCode(Long tenantId, String code) {
        if (tenantId == null || StringUtils.isBlank(code)) {
            return null;
        }
        LambdaQueryWrapper<SysRoleDO> wrapper = QueryConditions.lambda(SysRoleDO.class)
            .select(SysRoleDO::getId)
            .eqAlways(SysRoleDO::getTenantId, tenantId)
            .eqAlways(SysRoleDO::getCode, code)
            .eqAlways(SysRoleDO::getStatus, CommonStatus.ENABLED.getCode())
            .build();
        SysRoleDO dataObject = sysRoleMapper.selectOne(wrapper);
        return Optional.ofNullable(dataObject).map(SysRoleDO::getId).orElse(null);
    }

    @Override
    public boolean incrementVersion(Long roleId, Long tenantId, Integer expectedVersion) {
        if (roleId == null || expectedVersion == null) {
            return false;
        }
        var wrapper = UpdateConditions.lambda(SysRoleDO.class)
            .eq(SysRoleDO::getId, roleId)
            .workspace(SysRoleDO::getTenantId, tenantId)
            .eq(SysRoleDO::getVersion, expectedVersion)
            .setSql("version = version + 1")
            .setUpdateAudit()
            .build();
        return sysRoleMapper.update(null, wrapper) == 1;
    }

    @Override
    public boolean incrementVersions(Collection<Long> roleIds, Long tenantId) {
        if (ObjectUtils.isEmpty(roleIds)) {
            return true;
        }
        List<Long> sortedIds = roleIds.stream().filter(Objects::nonNull).distinct().sorted().toList();
        for (Long roleId : sortedIds) {
            var wrapper = UpdateConditions.lambda(SysRoleDO.class)
                .eq(SysRoleDO::getId, roleId)
                .workspace(SysRoleDO::getTenantId, tenantId)
                .setSql("version = version + 1")
                .setUpdateAudit()
                .build();
            if (sysRoleMapper.update(null, wrapper) != 1) {
                return false;
            }
        }
        return true;
    }

    @Override
    public SysRole findById(Long id) {
        SysRoleDO dataObject = sysRoleMapper.selectOne(scopedByIdWrapper(id));
        return sysRoleAssembler.toEntity(dataObject);
    }

    @Override
    public SysRoleVO findVOById(Long id) {
        SysRoleDO dataObject = sysRoleMapper.selectOne(scopedByIdWrapper(id));
        return sysRoleAssembler.toVO(dataObject);
    }

    @Override
    public List<SysRole> findByIds(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return List.of();
        }
        LambdaQueryWrapper<SysRoleDO> wrapper = scopedWrapper();
        wrapper.in(SysRoleDO::getId, ids);
        return sysRoleMapper.selectList(wrapper).stream().map(sysRoleAssembler::toEntity).toList();
    }

    @Override
    public void remove(Long id) {
        if (sysRoleMapper.delete(scopedByIdWrapper(id)) == 0) {
            throw BizException.i18n("common.row.not-accessible");
        }
    }

    @Override
    public void removeByIds(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return;
        }
        LambdaQueryWrapper<SysRoleDO> wrapper = scopedWrapper();
        wrapper.in(SysRoleDO::getId, ids);
        if (sysRoleMapper.delete(wrapper) != ids.size()) {
            throw BizException.i18n("common.row.not-accessible");
        }
    }

    /**
     * 构建当前工作区可见角色的基础查询条件
     *
     * @return {@link LambdaQueryWrapper} 平台上下文返回平台角色；租户上下文由全局拦截器追加当前租户范围
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private LambdaQueryWrapper<SysRoleDO> scopedWrapper() {
        LambdaQueryWrapper<SysRoleDO> wrapper = QueryConditions.lambda(SysRoleDO.class).build();
        applyPlatformScope(wrapper);
        return wrapper;
    }

    /**
     * 构建当前工作区按 ID 查询角色的条件
     *
     * @param id 角色 ID
     * @return {@link LambdaQueryWrapper} 带当前工作区和角色 ID 的查询条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private LambdaQueryWrapper<SysRoleDO> scopedByIdWrapper(Long id) {
        LambdaQueryWrapper<SysRoleDO> wrapper = scopedWrapper();
        wrapper.eq(SysRoleDO::getId, id);
        return wrapper;
    }

    /**
     * 平台上下文不会触发全局租户条件，因此在角色仓储显式限定为平台角色
     *
     * @param wrapper 待补充条件的查询构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private void applyPlatformScope(LambdaQueryWrapper<SysRoleDO> wrapper) {
        if (UserContextHolder.session().isPlatform()) {
            wrapper.isNull(SysRoleDO::getTenantId);
        }
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    public Map<Long, String> findNameMapByIds(Long tenantId, Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return Map.of();
        }
        LambdaQueryWrapper<SysRoleDO> wrapper = QueryConditions.lambda(SysRoleDO.class)
            .select(SysRoleDO::getId, SysRoleDO::getName)
            .inAlways(SysRoleDO::getId, ids)
            .workspace(SysRoleDO::getTenantId, tenantId)
            .build();
        return sysRoleMapper.selectList(wrapper).stream()
            .collect(Collectors.toMap(SysRoleDO::getId, SysRoleDO::getName, (existing, _) -> existing));
    }
}
