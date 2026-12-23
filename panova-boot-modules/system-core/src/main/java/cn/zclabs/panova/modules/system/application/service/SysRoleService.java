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

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.scaffold.AbstractService;
import cn.zclabs.panova.infrastructure.security.session.SessionRevocationManager;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.application.assembler.SysRoleAssembler;
import cn.zclabs.panova.modules.system.application.dto.role.SysRoleCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.role.SysRoleQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.role.SysRoleUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRole;
import cn.zclabs.panova.modules.system.domain.repository.*;
import cn.zclabs.panova.modules.system.domain.valueobject.SysRoleOwnership;
import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 角色应用服务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class SysRoleService
    extends AbstractService<SysRole, SysRoleVO, SysRoleQueryDTO, SysRoleCreateDTO, SysRoleUpdateDTO, SysRoleRepository> {

    private final SysRoleAssembler sysRoleAssembler;

    private final OperationLogRecorder operationLog;

    private final SysPositionRepository sysPositionRepository;
    private final SysPositionRoleRepository sysPositionRoleRepository;
    private final SysRoleDataRuleRepository sysRoleDataRuleRepository;
    private final SysRoleFieldRuleRepository sysRoleFieldRuleRepository;
    private final SysRoleMenuRepository sysRoleMenuRepository;
    private final SysRoleRepository sysRoleRepository;

    private final SessionRevocationManager sessionRevocationManager;

    private final UserContextCache userContextCache;
    private final IdentifierGenerator identifierGenerator;

    @Override
    protected SysRoleRepository repository() {
        return sysRoleRepository;
    }

    @Override
    protected SysRoleAssembler assembler() {
        return sysRoleAssembler;
    }

    /**
     * 查询全部角色列表
     *
     * @return {@link List} 角色返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public List<SysRoleVO> listAll() {
        return sysRoleRepository.findAll();
    }

    /**
     * 联表查询用户的全量角色列表（手动分配 + 岗位继承，已去重）
     *
     * @param userId 用户 ID
     * @return {@link List} 角色返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public List<SysRoleVO> listByUserId(Long userId) {
        return sysRoleRepository.findAllByUserId(userId);
    }

    /**
     * 联表查询用户的角色编码列表
     *
     * @param userId 用户 ID
     * @return {@link List} 角色编码列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public List<String> listCodesByUserId(Long userId) {
        return sysRoleRepository.findCodesByUserId(userId);
    }

    /**
     * 判断用户是否持有非删除的特权平台角色绑定（排除默认的 {@code COMMON_USER} 基础角色）
     *
     * @param userId 用户 ID
     * @return {@code boolean} 持有特权平台角色返回 {@code true}，用户 ID 为空或未持有特权平台角色返回 {@code false}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public boolean existsPlatformRoleByUserId(Long userId) {
        if (userId == null) {
            return false;
        }
        return sysRoleRepository.existsPlatformRoleByUserId(userId);
    }

    /**
     * 批量筛选属于指定租户的现存角色，调用上下文须能读取这些角色
     *
     * @param roleIds  角色 ID 集合
     * @param tenantId 归属租户 ID
     * @return {@link Set} 归属该租户的角色 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public Set<Long> listIdsOwnedByTenant(Collection<Long> roleIds, Long tenantId) {
        if (tenantId == null) {
            return Set.of();
        }
        return sysRoleRepository.findOwnershipsByIds(roleIds).stream()
            .filter(ownership -> tenantId.equals(ownership.tenantId()))
            .map(SysRoleOwnership::roleId)
            .collect(Collectors.toSet());
    }

    /**
     * 查询当前工作区内角色的归属租户 ID：平台工作区只读平台角色，租户工作区只读当前租户角色
     * 供角色菜单、角色用户等用例在写入前统一执行归属校验
     *
     * @param roleId 角色 ID
     * @return {@link Long} 平台角色返回 {@code null}；租户角色返回当前租户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public Long getCurrentContextRoleTenantId(Long roleId) {
        return requireCurrentContextRoleOwnership(roleId).tenantId();
    }

    /**
     * 判断当前工作区内的角色是否为内置管理员：平台后台看平台管理员，租户工作区看租户管理员
     * 内置管理员拥有全部数据范围与字段权限，不允许单独配置规则
     *
     * @param roleId 角色 ID
     * @return {@code boolean} 是内置管理员角色时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public boolean isBuiltinAdminRole(Long roleId) {
        SysRoleOwnership ownership = requireCurrentContextRoleOwnership(roleId);
        RoleCode builtin = ownership.isPlatform() ? RoleCode.PLATFORM_ADMIN : RoleCode.TENANT_ADMIN;
        return builtin.getCode().equals(ownership.code());
    }

    /**
     * 判断已读取的角色实体在当前工作区下是否为内置管理员，避免重复查询归属
     *
     * @param role 当前工作区内的角色实体
     * @return {@code boolean} 是内置管理员角色时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public boolean isBuiltinAdminRole(SysRole role) {
        RoleCode builtin = UserContextHolder.session().isPlatform() ? RoleCode.PLATFORM_ADMIN : RoleCode.TENANT_ADMIN;
        return role != null && builtin.getCode().equals(role.getCode());
    }

    /**
     * 校验角色属于当前工作区后返回角色实体
     *
     * @param roleId 角色 ID
     * @return {@link SysRole} 当前工作区内的角色实体
     * @throws BizException 角色不存在、已删除或不属于当前工作区时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public SysRole requireCurrentContextRole(Long roleId) {
        requireCurrentContextRoleOwnership(roleId);
        SysRole role = sysRoleRepository.findById(roleId);
        if (role == null) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "system.role.not-found");
        }
        return role;
    }

    /**
     * 按预期版本原子推进角色主记录版本一次，供菜单、数据、字段三类授权共享并发保护
     *
     * @param roleId          角色 ID
     * @param tenantId        角色归属租户 ID，平台角色传 {@code null}
     * @param expectedVersion 读取时获取的角色乐观锁版本
     * @return {@code boolean} 恰好更新 1 行时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public boolean incrementVersion(Long roleId, Long tenantId, int expectedVersion) {
        return sysRoleRepository.incrementVersion(roleId, tenantId, expectedVersion);
    }

    /**
     * 按角色主键升序去重递增指定工作区内一组角色的版本，供菜单撤销或补授联动使用
     *
     * @param roleIds  发生授权变化的角色 ID 集合
     * @param tenantId 归属租户 ID，平台角色传 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public void incrementVersions(Collection<Long> roleIds, Long tenantId) {
        VersionChecks.assertUpdated(sysRoleRepository.incrementVersions(roleIds, tenantId));
    }

    /**
     * 校验所有角色都属于当前工作区
     *
     * @param roleIds 角色 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public void assertCurrentContextRoles(Collection<Long> roleIds) {
        if (ObjectUtils.isEmpty(roleIds)) {
            return;
        }

        // 1. 去空后必须还有有效 ID
        Set<Long> requestedIds = new LinkedHashSet<>();
        roleIds.stream().filter(Objects::nonNull).forEach(requestedIds::add);
        if (requestedIds.isEmpty()) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "system.role.invalid");
        }

        // 2. 按当前工作区取作用域
        List<SysRoleOwnership> ownerships = sysRoleRepository.findOwnershipsByIds(requestedIds);
        UserContext.Session context = UserContextHolder.session();

        // 3. 角色数量与租户归属都符合要求才通过，平台工作区要求租户 ID 为 null
        boolean allInCurrentContext = ownerships.size() == requestedIds.size()
            && ownerships.stream().allMatch(ownership -> ownership.belongsTo(context));
        if (allInCurrentContext) {
            return;
        }
        log.warn("角色归属校验失败: contextType={}, tenantId={}, requestedRoleIds={}, matchedOwnerships={}",
            context.contextType(), context.tenantId(), requestedIds, ownerships);
        throw BizException.i18n(ResultCode.BAD_REQUEST, "system.role.unavailable");
    }

    /**
     * 查询角色授权用户 ID 集合（含手动分配 + 岗位继承，已去重）
     *
     * @param roleId 角色 ID
     * @return {@link Set} 用户 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public Set<Long> listAllocatedUserIdsByRoleId(Long roleId) {
        if (roleId == null) {
            return Set.of();
        }
        return sysRoleRepository.findAllocatedUserIdsByRoleIds(List.of(roleId));
    }

    /**
     * 批量查询多角色的授权用户 ID 集合（已去重）
     *
     * @param roleIds 角色 ID 集合
     * @return {@link Set} 用户 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public Set<Long> listAllocatedUserIdsByRoleIds(Collection<Long> roleIds) {
        if (ObjectUtils.isEmpty(roleIds)) {
            return Set.of();
        }
        Set<Long> dedup = new LinkedHashSet<>();
        roleIds.stream().filter(Objects::nonNull).forEach(dedup::add);
        return dedup.isEmpty() ? Set.of() : sysRoleRepository.findAllocatedUserIdsByRoleIds(dedup);
    }

    /**
     * 根据角色编码查询角色 ID（用于内置角色定位）
     *
     * @param code 角色编码
     * @return {@link Long} 角色 ID；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public Long getIdByCode(String code) {
        return Optional.ofNullable(sysRoleRepository.findByCode(code))
            .map(SysRole::getId)
            .orElse(null);
    }

    /**
     * 创建角色
     *
     * @param createDTO 创建请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    @BizTransactional
    public Long create(SysRoleCreateDTO createDTO) {
        // 保留编码只能由系统创建，再显式校验角色编码在当前工作区唯一
        assertCodeNotReserved(createDTO.getCode());
        assertCodeUnique(createDTO.getCode(), null);
        SysRole role = toCreateEntity(createDTO);
        // 内置标记由系统维护，外部新建统一视为非内置
        role.setBuiltin(FlagUtils.toValue(false));
        sysRoleRepository.save(role);
        operationLog.create(role.getId(), role.getCode())
            .record("system.operation.role.create");
        return role.getId();
    }

    /**
     * 更新角色
     *
     * @param updateDTO 更新请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    @BizTransactional
    public void update(SysRoleUpdateDTO updateDTO) {
        // 1. 先检查存在性再校验版本，拒绝缺版本、负数或过期版本
        SysRole existing = Optional.ofNullable(sysRoleRepository.findById(updateDTO.getId()))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.role.not-found"));
        VersionChecks.assertMatches(existing.getVersion(), updateDTO.getVersion());

        // 2. 生成更新实体并保留内置标记，内置角色不能改编码，普通角色确认编码唯一后再保存
        SysRole role = toUpdateEntity(updateDTO);
        role.setBuiltin(existing.getBuiltin());
        if (existing.isBuiltin()) {
            role.setCode(existing.getCode());
        } else if (role.getCode() != null && !Objects.equals(existing.getCode(), role.getCode())) {
            assertCodeNotReserved(role.getCode());
            assertCodeUnique(role.getCode(), updateDTO.getId());
        }
        VersionChecks.assertUpdated(sysRoleRepository.update(role));

        // 3. 事务内先捕获受影响用户，启用转禁用时提交后撤销登录态，其余场景仅清理权限缓存
        // MyBatis-Plus 默认 NOT_NULL 策略，DTO 未传 status 时不更新，应按 existing 的状态判断
        Integer finalStatus = ObjectUtils.getIfNull(role.getStatus(), existing::getStatus);
        boolean nowDisabled = CommonStatus.DISABLED.matches(finalStatus);
        boolean wasDisabled = CommonStatus.DISABLED.matches(existing.getStatus());
        Set<Long> affected = Set.copyOf(listAllocatedUserIdsByRoleId(updateDTO.getId()));
        boolean revokeSessions = nowDisabled && !wasDisabled;
        invalidateAffectedUsersAfterCommit(affected, revokeSessions);
        operationLog.update(updateDTO.getId(), existing.getCode())
            .record("system.operation.role.update");
    }

    /**
     * 查询租户 TENANT_ADMIN 角色 ID，不存在时返回 null
     *
     * @param tenantId 租户 ID
     * @return {@link Long} 角色 ID；不存在或已停用返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public Long getTenantAdminRoleId(Long tenantId) {
        return sysRoleRepository.findEnabledIdByTenantIdAndCode(tenantId, RoleCode.TENANT_ADMIN.getCode());
    }

    /**
     * 查询租户 COMMON_USER 角色 ID，不存在时返回 null
     *
     * @param tenantId 租户 ID
     * @return {@link Long} 角色 ID；不存在或已停用返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    public Long getTenantCommonUserRoleId(Long tenantId) {
        return sysRoleRepository.findEnabledIdByTenantIdAndCode(tenantId, RoleCode.COMMON_USER.getCode());
    }

    /**
     * 为完整建租等流程创建租户内置角色，编码在租户内唯一
     *
     * @param tenantId    租户ID（不可为 NULL）
     * @param code        角色编码（建议来自 {@code RoleCode} 内置常量）
     * @param name        角色显示名
     * @param description 角色描述
     * @return {@link Long} 新建角色的雪花主键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @BizTransactional
    public Long createTenantScopedRole(Long tenantId, String code, String name, String description) {
        if (tenantId == null) {
            throw BizException.i18n("system.role.tenant.required");
        }
        if (StringUtils.isAnyBlank(code, name)) {
            throw BizException.i18n("system.role.code-name.required");
        }
        Long id = (Long) identifierGenerator.nextId(null);
        sysRoleRepository.saveTenantScopedRole(id, tenantId, code, name, description, 1);
        return id;
    }

    /**
     * 校验角色编码不是系统保留编码；平台管理员、租户管理员等内置身份只能由系统创建，防止租户自建同名角色冒用特权
     *
     * @param code 待校验的角色编码
     * @throws BizException 编码为保留编码时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private void assertCodeNotReserved(String code) {
        if (RoleCode.isReserved(code)) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "system.role.code.reserved", code);
        }
    }

    /**
     * 校验角色编码在当前工作区唯一
     *
     * @param code      待校验的角色编码
     * @param excludeId 更新场景的当前角色 ID（创建时传 null）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private void assertCodeUnique(String code, Long excludeId) {
        if (StringUtils.isBlank(code)) {
            return;
        }
        SysRole conflict = sysRoleRepository.findByCode(code);
        if (conflict != null && !Objects.equals(conflict.getId(), excludeId)) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "system.role.code.already-exists", code);
        }
    }

    /**
     * 切换角色启用 / 禁用状态
     *
     * @param roleId 角色 ID
     * @param status 目标状态：0-禁用 1-启用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @BizTransactional
    public void updateStatus(Long roleId, Integer status) {
        // 1. 校验状态并取角色
        if (CommonStatus.isInvalid(status)) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "common.status.invalid");
        }
        SysRole role = Optional.ofNullable(sysRoleRepository.findById(roleId))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.role.not-found"));

        // 2. 未变化则返回
        if (Objects.equals(role.getStatus(), status)) {
            return;
        }
        role.setStatus(status);
        VersionChecks.assertUpdated(sysRoleRepository.update(role));

        // 3. 写入数据库后固定受影响用户，提交后再撤销登录态或清理缓存
        Set<Long> affected = Set.copyOf(listAllocatedUserIdsByRoleId(roleId));
        boolean revokeSessions = CommonStatus.DISABLED.matches(status);
        invalidateAffectedUsersAfterCommit(affected, revokeSessions);
        operationLog.update(roleId, role.getCode())
            .record("system.operation.role.status");
    }

    /**
     * 事务提交后递增结构版本号，角色停用时撤销受影响用户的登录态，其余情况只清理缓存
     *
     * @param affectedUsers  受角色变更影响的用户 ID 集合
     * @param revokeSessions 角色停用时为 {@code true}，撤销登录态；否则仅清理缓存
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private void invalidateAffectedUsersAfterCommit(Set<Long> affectedUsers, boolean revokeSessions) {
        Long tenantId = UserContextHolder.tenantId();
        AfterCommitAction.run(() -> {
            userContextCache.bumpStructureVersion(tenantId);
            if (revokeSessions) {
                sessionRevocationManager.revokeUserSessions(affectedUsers);
            } else {
                userContextCache.evict(affectedUsers, tenantId);
            }
        });
    }

    /**
     * 批量删除角色；内置角色、仍绑定用户/岗位授权或菜单权限的角色不允许删除，避免留下找不到角色的授权关系
     *
     * @param ids 角色 ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void remove(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return;
        }
        List<SysRole> removedRoles = assertRoleRemovable(ids);
        Set<Long> distinctIds = removedRoles.stream().map(SysRole::getId).collect(Collectors.toSet());
        Long tenantId = UserContextHolder.tenantId();
        List<Long> affectedPositionIds = sysPositionRoleRepository.findPositionIdsByRoleIds(distinctIds);
        if (!affectedPositionIds.isEmpty()) {
            sysPositionRoleRepository.removeByRoleIds(distinctIds);
            VersionChecks.assertUpdated(sysPositionRepository.incrementVersions(affectedPositionIds, tenantId));
        }
        sysRoleDataRuleRepository.removeByRoleIds(distinctIds);
        sysRoleFieldRuleRepository.removeByRoleIds(distinctIds);
        sysRoleRepository.removeByIds(distinctIds);
        removedRoles.forEach(role -> operationLog.delete(role.getId(), role.getCode())
            .record("system.operation.role.remove"));
        AfterCommitAction.run(() -> userContextCache.bumpStructureVersion(tenantId));
    }

    /**
     * 校验待删除角色集合是否可删除：内置角色、仍绑定用户、岗位或菜单的角色都不允许删除
     * 按集合整体校验，菜单与用户授权只判断存在性不加载明细
     *
     * @param roleIds 待删除的角色 ID 集合
     * @return {@link List} 已通过删除校验的角色
     * @throws BizException 角色缺失、为内置或存在任何绑定时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private List<SysRole> assertRoleRemovable(Collection<Long> roleIds) {
        // 1. 一次查出待删角色，数量不匹配说明有 ID 无效或已被并发删除
        Set<Long> distinctIds = roleIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        // 全部元素为 null 时过滤结果为空，须直接拒绝，避免后续校验和删除都被跳过
        if (distinctIds.isEmpty()) {
            throw BizException.i18n("system.role.invalid");
        }
        List<SysRole> roles = sysRoleRepository.findByIds(distinctIds);
        if (roles.size() != distinctIds.size()) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "system.role.not-found");
        }

        // 2. 内置角色不允许删除
        if (roles.stream().anyMatch(SysRole::isBuiltin)) {
            throw BizException.i18n("system.role.builtin.delete-forbidden");
        }

        // 3. 仍有菜单授权的角色不允许删除
        if (sysRoleMenuRepository.existsByRoleIds(distinctIds)) {
            throw BizException.i18n("system.role.has-menu");
        }

        // 4. 仍被用户或岗位继承的角色不允许删除，本次仅查询用户 ID
        if (!sysRoleRepository.findAllocatedUserIdsByRoleIds(distinctIds).isEmpty()) {
            throw BizException.i18n("system.role.has-binding");
        }
        return roles;
    }

    /**
     * 获取并校验单个角色的当前工作区归属
     *
     * @param roleId 角色 ID
     * @return {@link SysRoleOwnership} 已确认属于当前工作区的角色归属
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private SysRoleOwnership requireCurrentContextRoleOwnership(Long roleId) {
        if (roleId == null) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "system.role.selection.required");
        }
        List<SysRoleOwnership> ownerships = sysRoleRepository.findOwnershipsByIds(List.of(roleId));
        if (ownerships.size() != 1) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "system.role.not-found");
        }
        SysRoleOwnership ownership = ownerships.getFirst();
        UserContext.Session context = UserContextHolder.session();
        if (ownership.belongsTo(context)) {
            return ownership;
        }
        log.warn("角色操作被拒绝: contextType={}, tenantId={}, roleId={}, roleTenantId={}",
            context.contextType(), context.tenantId(), roleId, ownership.tenantId());
        throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "system.role.workspace.denied");
    }
}
