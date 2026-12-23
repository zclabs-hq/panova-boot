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
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.CollectionUtils;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.ratelimit.RateLimit;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.api.enums.LoginSessionRevokeReason;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.api.enums.TenantMemberJoinSource;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantUserJoinDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantUserProfileQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.user.SysUserCreateDTO;
import cn.zclabs.panova.modules.system.application.guard.TenantMemberGuard;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantUserProfileVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import cn.zclabs.panova.modules.system.domain.entity.SysIdentity;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantUser;
import cn.zclabs.panova.modules.system.domain.repository.SysIdentityRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 租户成员关系应用服务：只管理租户成员，租户、内置角色和套餐菜单的初始化由 {@code SysTenantCreationService} 按顺序完成
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysTenantUserService {

    private final SysLoginSessionService sysLoginSessionService;
    private final SysRoleService sysRoleService;
    private final SysTenantService sysTenantService;
    private final SysTenantQuotaService sysTenantQuotaService;
    private final SysUserRoleService sysUserRoleService;
    private final SysUserService sysUserService;

    private final SysIdentityRepository sysIdentityRepository;
    private final SysTenantUserRepository sysTenantUserRepository;

    private final OperationLogRecorder operationLog;

    private final TenantMemberGuard tenantMemberGuard;

    /**
     * 供租户创建流程新增启用成员，加入来源记为 {@link TenantMemberJoinSource#CREATED}
     *
     * @param tenantId 租户 ID
     * @param userId   用户 ID
     * @return {@link Long} 成员关系 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public Long join(Long tenantId, Long userId) {
        return join(tenantId, null, userId, CommonStatus.ENABLED.getCode(), TenantMemberJoinSource.CREATED);
    }

    /**
     * 复用已校验可进入状态的租户实体写入成员关系，避免重复查询租户
     *
     * @param tenant     已校验可进入状态的租户
     * @param userId     用户 ID
     * @param joinSource 加入来源
     * @return {@link Long} 成员关系 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public Long joinWithSource(SysTenant tenant, Long userId, TenantMemberJoinSource joinSource) {
        return joinWithSourceInternal(tenant.getId(), tenant, userId, joinSource);
    }

    /**
     * 在当前事务内按给定加入来源新增启用成员并绑定租户默认角色
     *
     * @param tenantId     目标租户 ID
     * @param loadedTenant 已读取的租户记录，可为 {@code null}
     * @param userId       目标用户 ID
     * @param joinSource   成员加入来源
     * @return {@link Long} 成员关系 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private Long joinWithSourceInternal(Long tenantId, SysTenant loadedTenant, Long userId, TenantMemberJoinSource joinSource) {
        // 1. 校验成员配额和重复加入，保存启用的成员关系
        Long membershipId = join(tenantId, loadedTenant, userId, CommonStatus.ENABLED.getCode(), joinSource);

        // 2. 在同一事务内绑定租户已有的基础角色，并记录成员加入
        assignTenantDefaultRole(tenantId, userId);
        operationLog.update(userId, null)
            .record("system.operation.tenant.member-add");
        return membershipId;
    }

    /**
     * 写入成员的状态与加入来源；每个用户在同一租户只能有一条有效成员关系，启用成员还要占用配额
     *
     * @param tenantId     租户 ID
     * @param loadedTenant 可选已读取租户实体，用于减少重复查库
     * @param userId       用户 ID
     * @param status       成员状态（0 禁用，1 启用）
     * @param joinSource   加入来源，{@code null} 按本租户新建处理
     * @return {@link Long} 成员关系 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private Long join(Long tenantId, SysTenant loadedTenant, Long userId, Integer status,
                      TenantMemberJoinSource joinSource) {
        if (tenantId == null || userId == null) {
            throw BizException.i18n("system.tenant-user.selection.incomplete");
        }
        if (CommonStatus.ENABLED.matches(status)) {
            if (loadedTenant != null) {
                sysTenantQuotaService.assertMemberIncrease(loadedTenant);
            } else {
                sysTenantQuotaService.assertMemberIncrease(tenantId);
            }
        }
        if (sysTenantUserRepository.existsByTenantIdAndUserId(tenantId, userId)) {
            throw BizException.i18n("system.tenant-user.already-member");
        }

        SysTenantUser membership = SysTenantUser.builder()
            .tenantId(tenantId)
            .userId(userId)
            .status(status)
            .joinSource(Objects.requireNonNullElse(joinSource, TenantMemberJoinSource.CREATED).getCode())
            .build();
        try {
            sysTenantUserRepository.save(membership);
        } catch (DuplicateKeyException ex) {
            // 唯一索引拒绝并发加入同一租户，并转换为与前置校验一致的业务异常
            throw BizException.i18n("system.tenant-user.already-member");
        }
        return membership.getId();
    }

    /**
     * 分页查询租户用户列表（成员关系 + 用户资料）；平台身份查传入租户，租户身份仅限当前租户
     *
     * @param queryDTO 查询条件（账号 / 昵称 / 真实姓名 / 手机号 / 成员状态）
     * @return {@link RPage} 租户用户分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public RPage<SysTenantUserProfileVO> pageUserProfiles(SysTenantUserProfileQueryDTO queryDTO) {
        Long tenantId = scopedTenantId(queryDTO.getTenantId());
        return sysTenantUserRepository.findUserProfilePage(queryDTO, tenantId);
    }

    /**
     * 平台后台将已有用户加入可进入的租户，持有平台角色的用户不可直接添加
     *
     * @param joinDTO 目标租户和用户的 ID
     * @return {@link Long} 成员关系 ID
     * @throws BizException 租户不可用、用户不存在、已是成员或目标持有平台角色时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public Long addMember(SysTenantUserJoinDTO joinDTO) {
        // 1. 平台后台可直接添加成员，目标租户须启用且仍在可进入的期限内
        WorkspaceContextGuard.assertPlatform();
        SysTenant tenant = sysTenantService.getActiveTenantOrThrow(joinDTO.getTenantId());

        // 2. 确认目标用户存在，且未绑定平台角色
        Optional.ofNullable(sysUserService.getById(joinDTO.getUserId()))
            .orElseThrow(() -> BizException.i18n("system.tenant-user.user.invalid"));
        if (sysUserRoleService.hasPlatformRole(joinDTO.getUserId())) {
            throw BizException.i18n("system.tenant-invitation.platform-user.rejected");
        }

        // 3. 以平台添加为来源建立成员关系，并尝试绑定租户基础角色
        return joinWithSource(tenant, joinDTO.getUserId(), TenantMemberJoinSource.PLATFORM);
    }

    /**
     * 在同一事务中创建全局账号、登录凭据和租户成员关系
     * 账号已存在时返回可邀请提示，无需查询该账号是否已是成员；操作人和租户分别限流，超限时返回 HTTP 429
     *
     * @param createDTO 用户创建请求
     * @return {@link Long} 新用户 ID
     * @throws BizException 不在租户工作区、账号已存在或提交超出限额时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @RateLimit(key = "'tenant-member-create:actor:' + #currentUserId", max = 10,
        secondaryKey = "'tenant-member-create:tenant:' + #currentTenantId", secondaryMax = 30,
        resultCode = ResultCode.RATE_LIMIT_EXCEEDED)
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public Long createMember(SysUserCreateDTO createDTO) {
        // 1. 只在租户工作区新增成员，平台工作区由用户接口直接创建普通账号
        Long tenantId = WorkspaceContextGuard.assertTenant();

        // 2. 已有账号交由邀请流程处理，响应不区分该账号是否已是本租户成员
        SysIdentity identity = sysIdentityRepository.findByTypeAndIdentifier(IdentityType.ACCOUNT,
            createDTO.getAccount());
        if (identity != null) {
            throw BizException.of(ResultCode.ACCOUNT_EXISTS_INVITABLE);
        }

        // 3. 表单里的启停只作用于本租户成员关系，账号本身保持启用，与租户内启停只改成员关系一致
        Integer memberStatus = Objects.requireNonNullElse(createDTO.getStatus(), CommonStatus.ENABLED.getCode());
        createDTO.setStatus(CommonStatus.ENABLED.getCode());

        // 4. 先执行用户创建流程保存全局账号、凭据并处理基础角色，再按表单状态建立成员关系
        Long userId = sysUserService.create(createDTO);
        join(tenantId, null, userId, memberStatus, TenantMemberJoinSource.CREATED);
        operationLog.update(userId, null)
            .record("system.operation.tenant.member-add");
        return userId;
    }

    /**
     * 按选定的登录方式定位受邀人；账号精确匹配，手机号和邮箱只匹配已验证、启用的登录身份
     * 不从用户资料中的联系方式推断登录身份
     *
     * @param identityType 登录账号、手机号或邮箱
     * @param identifier   要匹配的登录标识
     * @return {@link Long} 目标用户 ID，没有符合条件的账号时返回 {@code null}
     * @throws BizException 查找方式不支持或联系方式格式不正确时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public Long getUserIdByInvitationIdentifier(IdentityType identityType, String identifier) {
        boolean byContact = identityType != IdentityType.ACCOUNT;
        if (byContact) {
            SysIdentityService.assertContactType(identityType);
        }
        SysIdentity identity = byContact
            ? sysIdentityRepository.findVerifiedByTypeAndIdentifier(identityType,
            SysIdentityService.normalizeContact(identityType, identifier))
            : sysIdentityRepository.findByTypeAndIdentifier(identityType, identifier);
        if (identity == null || (byContact && !identity.isEnabled())) {
            return null;
        }

        SysUserVO user = sysUserService.getById(identity.getUserId());
        if (user == null || (byContact && !CommonStatus.ENABLED.matches(user.getStatus()))) {
            return null;
        }
        return identity.getUserId();
    }

    /**
     * 按用户 ID 查询资料，供邀请通知取得邀请人名称
     *
     * @param userId 用户 ID
     * @return {@link SysUserVO} 用户视图；不存在时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public SysUserVO getUserOrNull(Long userId) {
        return userId == null ? null : sysUserService.getById(userId);
    }

    /**
     * 确定成员或邀请查询使用的租户，租户工作区使用当前租户，平台后台须指定目标租户
     *
     * @param requestTenantId 平台后台指定的租户 ID
     * @return {@link Long} 查询使用的租户 ID
     * @throws BizException 以平台身份登录但未指定租户时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public Long scopedTenantId(Long requestTenantId) {
        if (UserContextHolder.session().isTenant()) {
            return UserContextHolder.tenantId();
        }
        if (requestTenantId == null) {
            throw BizException.i18n("system.tenant-user.tenant.required");
        }
        return requestTenantId;
    }

    /**
     * 给新加入的成员绑定本租户内置基础角色（COMMON_USER）；该角色由建租时创建，缺失属于配置异常，记录后跳过、不阻塞成员加入
     *
     * @param tenantId 租户 ID
     * @param userId   用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void assignTenantDefaultRole(Long tenantId, Long userId) {
        Long roleId = sysRoleService.getTenantCommonUserRoleId(tenantId);
        if (roleId == null) {
            log.warn("租户基础角色未初始化，跳过自动授权: tenantId={} userId={} code={}", tenantId, userId,
                RoleCode.COMMON_USER.getCode());
            return;
        }
        sysUserRoleService.bindUserToTenantScopedRole(tenantId, userId, roleId);
    }

    /**
     * 重置租户成员密码：委托 {@code SysUserService} 重写全局凭据并撤销现有登录态
     * 所有工作区共用同一份凭据，重置影响该用户在所有租户与平台的登录，不限于当前租户
     *
     * @param id          成员关系ID
     * @param newPassword 新密码（前端 SHA-256 哈希值）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @BizTransactional
    public void resetMemberPassword(Long id, String newPassword) {
        // 1. 查询成员关系，并确认当前用户有权操作该租户
        SysTenantUser membership = loadOperableMembership(id);

        // 2. 委托用户服务重置全局凭据（含内置 admin 保护、下线登录态）
        sysUserService.resetPassword(membership.getUserId(), newPassword);
    }

    /**
     * 批量逻辑删除租户成员关系，校验失败整体回滚
     * 保留用户资料以及此前在本租户的授权绑定
     *
     * @param ids 成员关系ID集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @BizTransactional
    public void removeMembers(Collection<Long> ids) {
        removeMemberships(ids);
    }

    /**
     * 移除成员关系的流程，供按成员关系和按用户两个入口共用，事务由调用方负责
     *
     * @param ids 成员关系ID集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void removeMemberships(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return;
        }
        // 1. 批量校验，一次载入全部成员，逐一检查成员是否存在、是否有权操作该租户以及是否为受保护的所有者
        List<SysTenantUser> memberships = loadOperableMemberships(ids);
        tenantMemberGuard.assertNoneAreTenantOwner(memberships);

        // 2. 单次批量逻辑删除成员关系
        sysTenantUserRepository.removeByIds(ids);
        memberships.forEach(member -> operationLog.update(member.getUserId(), null)
            .record("system.operation.tenant.member-remove"));

        // 3. 撤销被移除成员在各自租户内的活跃会话
        revokeMemberSessions(memberships);
    }

    /**
     * 切换租户成员启用 / 禁用状态：仅约束该用户在本租户内是否可用，不影响全局状态与其他租户成员关系；禁用租户所有者被拒绝
     *
     * @param id     成员关系ID
     * @param status 目标状态：0-禁用 1-启用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void updateMemberStatus(Long id, Integer status) {
        applyMemberStatus(id, status);
    }

    /**
     * 切换成员状态的流程，供按成员关系和按用户两个入口共用，事务由调用方负责
     *
     * @param id     成员关系ID
     * @param status 目标状态：0-禁用 1-启用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void applyMemberStatus(Long id, Integer status) {
        if (CommonStatus.isInvalid(status)) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "common.status.invalid");
        }
        // 1. 载入成员关系并校验可操作范围
        SysTenantUser membership = loadOperableMembership(id);

        // 2. 禁用成员前拒绝对租户所有者操作，启用无此限制
        if (CommonStatus.DISABLED.matches(status)) {
            tenantMemberGuard.assertNotTenantOwner(membership.getTenantId(), membership.getUserId());
        }

        // 3. 状态变化才写入，重新启用成员前须检查成员配额
        if (Objects.equals(membership.getStatus(), status)) {
            return;
        }
        if (CommonStatus.ENABLED.matches(status)) {
            sysTenantQuotaService.assertMemberIncrease(membership.getTenantId());
        }
        membership.setStatus(status);
        VersionChecks.assertUpdated(sysTenantUserRepository.update(membership));

        // 4. 禁用成员时只撤销其在本租户的活跃会话
        if (CommonStatus.DISABLED.matches(status)) {
            sysLoginSessionService.revokeActiveByUserIdsAndTenantId(List.of(membership.getUserId()),
                membership.getTenantId(), LoginSessionRevokeReason.TENANT_MEMBER_DISABLED);
        }
        operationLog.update(membership.getUserId(), null)
            .record("system.operation.tenant.member-status");
    }

    /**
     * 撤销一批成员在各自租户内的活跃会话：按租户分组后逐租户批量作废，避免逐成员更新数据库
     *
     * @param memberships 已校验通过的成员关系集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private void revokeMemberSessions(List<SysTenantUser> memberships) {
        Map<Long, List<Long>> userIdsByTenant = memberships.stream().collect(Collectors.groupingBy(
            SysTenantUser::getTenantId, Collectors.mapping(SysTenantUser::getUserId, Collectors.toList())));
        userIdsByTenant.forEach((tenantId, userIds) -> sysLoginSessionService
            .revokeActiveByUserIdsAndTenantId(userIds, tenantId, LoginSessionRevokeReason.TENANT_MEMBER_REMOVED));
    }

    /**
     * 按用户切换当前租户内的成员启停状态，供租户用户管理页使用；只改成员关系，不影响该账号在平台和其他租户的状态
     *
     * @param userId 用户 ID
     * @param status 目标状态：0-禁用 1-启用
     * @throws BizException 不在租户工作区、用户不是本租户成员或禁用租户所有者时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void updateCurrentMemberStatus(Long userId, Integer status) {
        Long tenantId = WorkspaceContextGuard.assertTenant();
        SysTenantUser membership = Optional.ofNullable(
                sysTenantUserRepository.findByTenantIdAndUserId(tenantId, userId))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.user.not-found"));
        applyMemberStatus(membership.getId(), status);
    }

    /**
     * 按用户把成员移出当前租户，供租户用户管理页使用；只删除成员关系，不删除账号
     *
     * @param userIds 用户 ID 集合
     * @throws BizException 不在租户工作区、任一用户不是本租户成员或包含租户所有者时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @BizTransactional
    public void removeCurrentMembers(Collection<Long> userIds) {
        // 1. 只能移出当前租户的成员
        Long tenantId = WorkspaceContextGuard.assertTenant();
        Set<Long> distinctUserIds = CollectionUtils.toUniqueSet(userIds);
        if (distinctUserIds.isEmpty()) {
            throw BizException.i18n("system.tenant-user.remove.required");
        }

        // 2. 任一用户不是本租户成员时整体拒绝，避免只移出一部分
        List<SysTenantUser> memberships = sysTenantUserRepository.findByTenantIdAndUserIds(tenantId, distinctUserIds);
        if (memberships.size() < distinctUserIds.size()) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "system.tenant-user.members.not-found");
        }

        // 3. 复用成员移除流程，包括所有者保护、逻辑删除成员关系和下线本租户会话
        removeMemberships(memberships.stream().map(SysTenantUser::getId).toList());
    }

    /**
     * 载入可维护的成员关系并校验存在性与操作范围：租户身份仅限当前租户成员，平台身份可管理不同租户
     *
     * @param id 成员关系ID
     * @return {@link SysTenantUser} 校验通过的成员关系
     * @throws BizException 成员不存在或跨租户越权时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private SysTenantUser loadOperableMembership(Long id) {
        SysTenantUser membership = Optional.ofNullable(sysTenantUserRepository.findById(id))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.tenant-user.member.not-found"));
        assertOperableScope(membership);
        return membership;
    }

    /**
     * 批量载入成员关系并逐一断言可操作范围（供批量移除等用例，替代逐个 {@link #loadOperableMembership} 的 N 次查询）
     *
     * @param ids 成员关系ID集合
     * @return {@link List} 全部成员关系
     * @throws BizException 任一成员关系未查到或不在当前工作区可操作范围内时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private List<SysTenantUser> loadOperableMemberships(Collection<Long> ids) {
        // 去除 null 元素并去重，请求体列表可能含 null，直接调用 Set.copyOf 会抛出空指针异常，去重后数量对比才准确
        Set<Long> distinctIds = ids.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (distinctIds.isEmpty()) {
            throw BizException.i18n("system.tenant-user.remove.required");
        }
        List<SysTenantUser> memberships = sysTenantUserRepository.findByIds(distinctIds);

        // 任意 ID 已被移除或不存在时整体拒绝，避免只删除一部分
        if (memberships.size() < distinctIds.size()) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "system.tenant-user.members.not-found");
        }
        memberships.forEach(this::assertOperableScope);
        return memberships;
    }

    /**
     * 确认当前登录身份可以操作当前成员关系：租户身份仅限当前租户成员
     * 因 {@code sys_tenant_user} 无自动租户过滤，须显式比较成员所属租户与当前租户
     *
     * @param membership 成员关系
     * @throws BizException 以租户身份登录却操作其他租户成员时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void assertOperableScope(SysTenantUser membership) {
        if (UserContextHolder.session().isTenant()
            && !Objects.equals(membership.getTenantId(), UserContextHolder.tenantId())) {
            log.warn("跨租户成员维护被拒绝: currentTenantId={}, membershipTenantId={}, membershipId={}",
                UserContextHolder.tenantId(), membership.getTenantId(), membership.getId());
            throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "system.tenant-user.maintain.denied");
        }
    }
}
