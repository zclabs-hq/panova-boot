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
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.infrastructure.security.login.LoginLockManager;
import cn.zclabs.panova.infrastructure.security.session.SessionRevocationManager;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.sensitive.SensitiveType;
import cn.zclabs.panova.infrastructure.transaction.AfterCommitAction;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.api.enums.LoginSessionRevokeReason;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.api.file.dto.FileContentDTO;
import cn.zclabs.panova.modules.system.application.assembler.SysUserAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysUserContextAssembler;
import cn.zclabs.panova.modules.system.application.dto.dept.SysDeptQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.org.SysOrgQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.user.*;
import cn.zclabs.panova.modules.system.application.guard.TenantMemberGuard;
import cn.zclabs.panova.modules.system.application.guard.UserGuard;
import cn.zclabs.panova.modules.system.controller.vo.dept.SysDeptTreeVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuVO;
import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleVO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysRuntimeSettingVO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingViewVO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysUserPreferenceSettingVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantSubscriptionStatusVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserLoginLockVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserSignatureVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import cn.zclabs.panova.modules.system.domain.entity.*;
import cn.zclabs.panova.modules.system.domain.enums.RoleUserAssignType;
import cn.zclabs.panova.modules.system.domain.repository.*;
import cn.zclabs.panova.modules.system.domain.setting.MessageSetting;
import cn.zclabs.panova.modules.system.domain.setting.PasswordSetting;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.PropertyKey;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 系统用户应用服务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysUserService
    extends AbstractService<SysUser, SysUserVO, SysUserQueryDTO, SysUserCreateDTO, SysUserUpdateDTO, SysUserRepository> {

    /**
     * 会累计登录失败次数的登录方式，顺序即锁定状态的展示顺序；扫码登录不校验凭据，不在其中
     */
    private static final List<IdentityType> LOGIN_LOCK_IDENTITY_TYPES = List.of(IdentityType.ACCOUNT, IdentityType.EMAIL,
        IdentityType.PHONE);

    /**
     * 未配置到期提醒天数时使用的即将到期窗口
     */
    private static final int DEFAULT_EXPIRING_WITHIN_DAYS = 7;

    private final SysUserAssembler sysUserAssembler;
    private final SysUserContextAssembler sysUserContextAssembler;

    private final SysIdentityRepository sysIdentityRepository;
    private final SysRoleRepository sysRoleRepository;
    private final SysTenantRepository sysTenantRepository;
    private final SysTenantUserRepository sysTenantUserRepository;
    private final SysUserDeptRepository sysUserDeptRepository;
    private final SysUserOrgRepository sysUserOrgRepository;
    private final SysUserPositionRepository sysUserPositionRepository;
    private final SysUserRepository sysUserRepository;

    private final SysDeptPositionService sysDeptPositionService;
    private final SysDeptService sysDeptService;
    private final SysFileService sysFileService;
    private final SysIdentityService sysIdentityService;
    private final SysImpersonationSessionService sysImpersonationSessionService;
    private final SysLoginSessionService sysLoginSessionService;
    private final SysMenuService sysMenuService;
    private final SysOrgService sysOrgService;
    private final SysRoleService sysRoleService;
    private final SysSettingRuntimeService sysSettingRuntimeService;
    private final SysSettingValueService sysSettingValueService;
    private final SysUserDeptService sysUserDeptService;
    private final SysUserOrgService sysUserOrgService;
    private final SysUserPositionService sysUserPositionService;
    private final SysUserPreferenceService sysUserPreferenceService;
    private final SysUserRoleService sysUserRoleService;

    private final LoginLockManager loginLockManager;
    private final SessionRevocationManager sessionRevocationManager;
    private final PasswordEncoder passwordEncoder;

    private final TenantMemberGuard tenantMemberGuard;
    private final UserGuard userGuard;

    private final UserContextCache userContextCache;

    private final OperationLogRecorder operationLog;

    @Override
    protected SysUserRepository repository() {
        return sysUserRepository;
    }

    @Override
    protected SysUserAssembler assembler() {
        return sysUserAssembler;
    }

    /**
     * 获取当前登录用户上下文
     *
     * @return {@link SysUserContextVO} 当前登录用户上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public SysUserContextVO getCurrentContext() {
        // 1. 每次按主键加载用户，拒绝已删除账号，并保留密码安全计算要用的改密时间
        SysUser user = requireUserById(UserContextHolder.userId());
        Long tenantId = UserContextHolder.tenantId();

        // 2. 角色、菜单、权限和组织部门按用户和工作区复用；资料摘要用本次查到的用户重算
        SysUserContextVO context = currentCachedView(user, tenantId);

        // 当前用户上下文接口与 Sa-Token 使用同一份权限结果，菜单迁移或授权变化后，页面初始化会刷新当前身份缓存
        userContextCache.savePermissions(user.getId(), tenantId, context.getPermissions());

        // 3. 登录身份（平台/租户）只属于本次请求，查询其他用户资料时不写入
        SysUserContextVO.Workspace workspace = buildCurrentWorkspace(context);

        // 4. 后台完整设置只在服务端用于计算偏好和密码策略，返回前端时只带外观、水印和改密规则，不含登录会话策略等后台配置
        SysSettingViewVO runtimeSettings = currentRuntimeSettings();
        SysRuntimeSettingVO settings = sysUserContextAssembler.toRuntimeSettings(runtimeSettings);

        // 5. 在运行时设置上合并个人偏好，读取失败时省略该字段，由前端使用本地默认值
        SysUserPreferenceSettingVO preferences = currentEffectivePreferences(user);
        alignRequestTimeZone(preferences);

        // 6. 密码安全状态基于当前工作区的密码策略与最近改密时间算好，供前端强制改密或临期提醒
        SysUserContextVO.PasswordSecurity passwordSecurity = getPasswordSecurity(user);

        return context.toBuilder()
            .capabilities(sysSettingRuntimeService.getCapabilities())
            .user(contextProfile(user, false))
            .contextType(UserContextHolder.workspaceType().getCode())
            .workspace(workspace)
            .settings(settings)
            .preferences(preferences)
            .passwordSecurity(passwordSecurity)
            .build();
    }

    /**
     * 读取当前用户的上下文视图，未命中时按当前用户与工作区重新组装并写入缓存
     *
     * @param user     已加载的当前用户
     * @param tenantId 当前租户 ID；平台身份为 {@code null}
     * @return {@link SysUserContextVO} 角色、菜单、权限和组织部门视图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private SysUserContextVO currentCachedView(SysUser user, Long tenantId) {
        return userContextCache.getView(user.getId(), tenantId, SysUserContextVO.class)
            .orElseGet(() -> userContextCache.loadAndSaveView(
                user.getId(), tenantId, SysUserContextVO.class,
                () -> buildContext(user),
                ignored -> true));
    }

    /**
     * 用本次查询的用户资料生成摘要，租户工作区的用户管理详情隐藏账号的全局最近登录 IP 和时间
     * 本人查看自己的上下文时保留这两个字段
     *
     * @param user          本次查询的用户
     * @param maskLoginInfo 是否隐藏最近登录 IP 和时间
     * @return {@link SysUserContextVO.Profile} 上下文中的用户资料摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private SysUserContextVO.Profile contextProfile(SysUser user, boolean maskLoginInfo) {
        SysUserContextVO.Profile profile = sysUserAssembler.toContextProfile(user);
        if (profile != null && maskLoginInfo) {
            profile.setLastLoginIp(null);
            profile.setLastLoginTime(null);
        }
        return profile;
    }

    /**
     * 按当前会话中的 ID 选出租户、组织、部门和岗位，普通登录和代入使用相同规则
     *
     * @param context 已组装的用户角色与归属上下文
     * @return {@link SysUserContextVO.Workspace} 当前会话工作上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private SysUserContextVO.Workspace buildCurrentWorkspace(SysUserContextVO context) {
        UserContext.Session session = UserContextHolder.session();
        SysTenant tenant = session.tenantId() == null ? null : sysTenantRepository.findById(session.tenantId());
        SysUserContextVO.TenantSummary tenantSummary = sysUserContextAssembler.toTenantSummary(tenant);
        if (tenant != null && tenantSummary != null) {
            tenantSummary.setSubscriptionStatus(subscriptionStatus(tenant));
        }

        return SysUserContextVO.Workspace.builder()
            .tenant(tenantSummary)
            .currentOrg(matchSummary(context.getOrganizations(), session.currentOrgId(), SysUserContextVO.OrgSummary::getId))
            .currentDept(matchSummary(context.getDepartments(), session.currentDeptId(), SysUserContextVO.DeptSummary::getId))
            .currentPosition(matchSummary(context.getPositions(), session.currentPositionId(), SysUserContextVO.PositionSummary::getId))
            .build();
    }

    /**
     * 按本次读取的租户资料计算订阅状态，避免上下文缓存保留旧的到期提醒
     *
     * @param tenant 当前令牌绑定的租户
     * @return {@link SysTenantSubscriptionStatusVO} 到期状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private SysTenantSubscriptionStatusVO subscriptionStatus(SysTenant tenant) {
        SysTenant.SubscriptionState state = tenant.subscriptionState(
            LocalDate.now(SysTenant.EXPIRATION_ZONE), expiringWithinDays());
        return new SysTenantSubscriptionStatusVO(tenant.getExpiredDate(), tenant.graceUntil(),
            state == SysTenant.SubscriptionState.EXPIRING, state == SysTenant.SubscriptionState.GRACE,
            state == SysTenant.SubscriptionState.EXPIRED);
    }

    /**
     * 使用平台消息设置中最大的提醒天数，决定提前多少天显示即将到期；未配置时使用默认天数
     *
     * @return {@code int} 即将到期的提前天数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private int expiringWithinDays() {
        MessageSetting setting = sysSettingValueService.getMessageSetting(null);
        List<Integer> days = setting == null ? null : setting.tenantExpiryReminderDays();
        if (days == null) {
            return DEFAULT_EXPIRING_WITHIN_DAYS;
        }
        return days.stream().filter(Objects::nonNull).mapToInt(Integer::intValue).max()
            .orElse(DEFAULT_EXPIRING_WITHIN_DAYS);
    }

    /**
     * 按 ID 从已经加载的上下文摘要中找当前项
     *
     * @param values   摘要列表
     * @param id       当前项 ID
     * @param idGetter 摘要 ID 读取方法
     * @param <T>      摘要类型
     * @return {@code T} 匹配的摘要；未找到时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private static <T> T matchSummary(List<T> values, Long id, Function<T, Long> idGetter) {
        if (id == null) {
            return null;
        }
        return values.stream().filter(value -> Objects.equals(idGetter.apply(value), id)).findFirst().orElse(null);
    }

    /**
     * 按生效密码策略和最近改密时间计算当前用户的密码到期状态
     * 策略读取失败或缺失时返回 null
     *
     * @param user 当前登录用户，由调用方查好传入，避免重复查库；为空时返回 {@code null}
     * @return {@link SysUserContextVO.PasswordSecurity} 密码安全状态；无法判定时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public SysUserContextVO.PasswordSecurity getPasswordSecurity(SysUser user) {
        if (user == null) {
            return null;
        }
        // 强制改密标记优先于有效期策略，用户上下文直接返回密码已过期
        if (user.isPasswordChangeRequired()) {
            return SysUserContextVO.PasswordSecurity.builder()
                .expired(true)
                .daysRemaining(0)
                .build();
        }
        PasswordSetting policy = currentPasswordPolicy();
        if (policy == null) {
            return null;
        }

        // 1. 有效期为 0 表示永不过期，返回空结果，前端不做任何提醒
        if (policy.expireDays() == 0) {
            return SysUserContextVO.PasswordSecurity.builder().build();
        }

        // 2. 密码年龄以最近改密时间为准，历史用户为空时回退建号时间，避免空值漏判或误判
        Instant anchor = user.passwordAnchor();
        if (anchor == null) {
            return SysUserContextVO.PasswordSecurity.builder().build();
        }

        // 3. 到期状态与每日到期提醒任务共用同一算法，剩余 <= 0 为过期，落入提醒窗口为临期
        PasswordSetting.Expiry expiry = policy.expiryOf(anchor, Instant.now());
        boolean expired = expiry.expired();
        boolean expiring = !expired && expiry.daysRemaining() <= policy.expireRemindDays();
        return SysUserContextVO.PasswordSecurity.builder()
            .expired(expired)
            .expiring(expiring)
            .daysRemaining(expired ? 0 : (int) expiry.daysRemaining())
            .build();
    }

    /**
     * 只把本次请求线程上的时区改成刚算出的生效偏好；不写回 Redis，身份缓存仍由认证构建流程维护
     *
     * @param preferences 同一请求里已经合并好的生效偏好
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void alignRequestTimeZone(SysUserPreferenceSettingVO preferences) {
        if (preferences == null || preferences.timeZone() == null) {
            return;
        }
        UserContext current = UserContextHolder.peek();
        if (current == null || preferences.timeZone().equals(current.timeZone())) {
            return;
        }
        UserContextHolder.set(current.withTimeZone(preferences.timeZone()));
    }

    /**
     * 用已经加载的用户计算生效偏好；读取失败时不返回偏好，登录继续，前端用内置默认值
     *
     * @param user 当前登录用户
     * @return {@link SysUserPreferenceSettingVO} 生效偏好；读取失败时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private SysUserPreferenceSettingVO currentEffectivePreferences(SysUser user) {
        try {
            return sysUserPreferenceService.getEffectivePreference(user);
        } catch (RuntimeException exception) {
            log.warn("用户偏好读取失败，回退默认值: userId={}, contextType={}",
                UserContextHolder.userId(), UserContextHolder.workspaceType(), exception);
            return null;
        }
    }

    /**
     * 读取平台密码策略；读取失败时不计算密码安全状态，登录继续
     *
     * @return {@link PasswordSetting} 密码策略；读取失败时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private PasswordSetting currentPasswordPolicy() {
        try {
            return sysSettingRuntimeService.getPasswordPolicy();
        } catch (RuntimeException exception) {
            log.warn("密码策略读取失败，跳过密码安全判定: userId={}, contextType={}",
                UserContextHolder.userId(), UserContextHolder.workspaceType(), exception);
            return null;
        }
    }

    /**
     * 读取当前会话生效的运行时系统设置，随用户上下文返回；读取失败时不返回设置，
     * 不阻断登录，前端在缺省时回退内置默认值
     *
     * @return {@link SysSettingViewVO} 运行时系统设置；读取失败时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private SysSettingViewVO currentRuntimeSettings() {
        try {
            return sysSettingRuntimeService.getCurrentSettings();
        } catch (RuntimeException exception) {
            log.warn("运行时系统设置读取失败，回退默认值: userId={}, contextType={}",
                UserContextHolder.userId(), UserContextHolder.workspaceType(), exception);
            return null;
        }
    }

    /**
     * 根据用户 ID 一次查询并返回组织、部门、岗位、角色、菜单和权限
     *
     * @param userId 用户 ID
     * @return {@link SysUserContextVO} 用户上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public SysUserContextVO getContextById(Long userId) {
        tenantMemberGuard.assertCurrentTenantMember(userId);
        SysUser user = requireUserById(userId);
        SysUserContextVO context = buildContext(user);
        fillDeptLeaders(context.getDepartments());
        if (UserContextHolder.session().isTenant()) {
            SysTenantUser member = Optional.ofNullable(
                    sysTenantUserRepository.findByTenantIdAndUserId(UserContextHolder.tenantId(), userId))
                .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.user.not-found"));
            return context.toBuilder()
                .memberId(member.getId())
                .memberVersion(member.getVersion())
                .build();
        }
        return context.toBuilder()
            .memberVersion(user.getVersion())
            .build();
    }

    /**
     * 按 ID 查询工作区内的用户详情：租户工作区只能查看本租户成员，平台工作区不限制
     *
     * @param userId 用户 ID
     * @return {@link SysUserVO} 用户详情
     * @throws BizException 用户不存在、已删除或不是当前租户成员时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public SysUserVO getWorkspaceUserById(Long userId) {
        tenantMemberGuard.assertCurrentTenantMember(userId);
        return Optional.ofNullable(getById(userId))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.user.not-found"));
    }

    /**
     * 回填各部门归属的直属上级姓名和有效性；上级离开工作区或被停用后仍显示姓名，由前端提示重新选择；
     * 只用于查看指定用户，登录上下文会缓存，不带这两项
     *
     * @param departments 部门归属摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void fillDeptLeaders(List<SysUserContextVO.DeptSummary> departments) {
        Set<Long> leaderIds = departments.stream().flatMap(dept -> Optional.ofNullable(dept.getLeaderUserIds()).stream())
            .flatMap(List::stream).collect(Collectors.toSet());
        if (leaderIds.isEmpty()) {
            return;
        }
        Set<Long> activeIds = new HashSet<>(sysUserRepository.findActiveWorkspaceMemberIds(UserContextHolder.tenantId(), leaderIds));
        Map<Long, SysUserVO> users = getVOMapByIds(leaderIds);
        departments.forEach(dept -> dept.setLeaders(Objects.requireNonNullElse(dept.getLeaderUserIds(), List.<Long>of()).stream()
            .map(leaderId -> SysUserContextVO.Leader.builder()
                .id(leaderId)
                .name(Optional.ofNullable(users.get(leaderId)).map(this::displayName).orElse(null))
                .validFlag(FlagUtils.toValue(activeIds.contains(leaderId)))
                .build())
            .toList()));
    }

    /**
     * 用户展示名称：真实姓名优先，其次昵称，最后账号
     *
     * @param user 用户视图对象
     * @return {@link String} 展示名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private String displayName(SysUserVO user) {
        return StringUtils.firstNonBlank(user.getRealName(), user.getNickname(), user.getAccount());
    }

    /**
     * 写入最近登录 IP 和时间，与登录会话在同一事务中保存
     *
     * @param userId    用户 ID
     * @param loginIp   登录 IP
     * @param loginTime 登录时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public void updateLoginInfo(Long userId, String loginIp, Instant loginTime) {
        sysUserRepository.updateLoginInfo(userId, loginIp, loginTime);
    }

    /**
     * 按 ID 查询要修改的用户，不存在或已删除时按资源不存在中止
     *
     * @param userId 用户 ID
     * @return {@link SysUser} 用户实体
     * @throws BizException 用户不存在时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private SysUser requireUserById(Long userId) {
        return Optional.ofNullable(sysUserRepository.findById(userId))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.user.not-found"));
    }

    /**
     * 用已查出的用户实体组装上下文，返回组织、部门、岗位、角色、菜单和权限；
     * 由 {@link #getContextById(Long)} 与当前用户上下文共用，避免各自重复查询用户
     *
     * @param user 用户实体
     * @return {@link SysUserContextVO} 用户上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private SysUserContextVO buildContext(SysUser user) {
        Long userId = user.getId();

        // 1. 查询角色，并按当前身份读取用户获得授权的启用菜单
        //    平台管理员使用平台域菜单，租户管理员使用本租户已开通菜单，其他用户按角色授权查询
        List<SysRoleVO> roles = sysRoleRepository.findEnabledByUserId(userId);
        List<String> roleCodes = roles.stream().map(SysRoleVO::getCode).toList();
        Long tenantId = UserContextHolder.tenantId();
        List<SysMenuVO> menus = sysMenuService.listGrantedMenus(userId, roleCodes, tenantId);

        // 2. 组装前端所需的上下文结构，平台管理员标志由角色编码判定，不单独下发
        return SysUserContextVO.builder().user(contextProfile(user, UserContextHolder.session().isTenant()))
            // 角色、权限、菜单
            .roles(sysUserContextAssembler.toRoleSummaries(roles))
            .permissions(SysMenuService.permissionsOf(menus))
            .menus(sysMenuService.buildNavMenuTree(menus))
            // 组织 / 部门 / 岗位关系
            .organizations(buildOrgSummaries(userId))
            .departments(buildDeptSummaries(userId))
            .positions(buildPositionSummaries(userId))
            .build();
    }

    /**
     * 获取用户配置选项
     *
     * @return {@link SysUserContextVO.Options} 用户配置选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public SysUserContextVO.Options getContextOptions() {
        List<SysDeptTreeVO> deptTree = sysDeptService.getTree(new SysDeptQueryDTO());
        return SysUserContextVO.Options.builder()
            .roles(sysUserContextAssembler.toRoleSummaries(sysRoleService.listAll()))
            .positions(sysDeptPositionService.listContextPositionOptions(deptTree))
            .orgTree(sysUserContextAssembler.toOrgTreeSummaries(sysOrgService.getTree(new SysOrgQueryDTO())))
            .deptTree(sysUserContextAssembler.toDeptTreeSummaries(deptTree))
            .leaderCandidates(sysUserRepository.findActiveWorkspaceMembers(UserContextHolder.tenantId())).build();
    }

    /**
     * 根据用户 ID 集合批量查询用户视图并按 ID 建索引，供其他业务补充账号和姓名等展示字段
     *
     * @param ids 用户ID集合
     * @return {@link Map} 用户ID到用户视图对象的映射；入参为空时返回空映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public Map<Long, SysUserVO> getVOMapByIds(Collection<Long> ids) {
        if (ObjectUtils.isEmpty(ids)) {
            return Map.of();
        }
        return sysUserRepository.findVOMapByIds(ids);
    }

    /**
     * 更新指定用户上下文配置
     *
     * @param userId    用户 ID
     * @param updateDTO 用户上下文配置更新请求对象
     * @return {@link Integer} 更新后的成员或平台账号版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @BizTransactional
    public Integer updateContext(Long userId, SysUserContextUpdateDTO updateDTO) {
        // 1. 受保护管理员断言，租户工作区只能配置本租户成员，并确认用户存在
        assertProtectedAdminOperable(userId);
        tenantMemberGuard.assertCurrentTenantMember(userId);
        SysUser user = requireUserById(userId);

        // 2. 先按工作区核对并原子递增主记录版本（租户核对成员 ID + 版本，平台核对账号版本）
        int expectedVersion;
        if (UserContextHolder.session().isTenant()) {
            Long tenantId = UserContextHolder.tenantId();
            SysTenantUser member = Optional.ofNullable(
                    sysTenantUserRepository.findByTenantIdAndUserId(tenantId, userId))
                .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.user.not-found"));
            expectedVersion = VersionChecks.assertMatchedIdAndVersion(
                member, updateDTO.getMemberId(), updateDTO.getMemberVersion());
            VersionChecks.assertUpdated(sysTenantUserRepository.incrementVersion(
                member.getId(), tenantId, expectedVersion));
        } else {
            if (updateDTO.getMemberId() != null) {
                throw BizException.of(ResultCode.CONCURRENT_UPDATE);
            }
            expectedVersion = VersionChecks.assertMatches(user.getVersion(), updateDTO.getMemberVersion());
            VersionChecks.assertUpdated(sysUserRepository.incrementVersion(userId, expectedVersion));
        }

        // 3. 按组织、部门、岗位顺序绑定，下游校验依赖上游结果
        Set<Long> orgIds = sysUserOrgService.bindContext(userId, updateDTO.getOrganizations());
        // 部门绑定负责注册本次上下文重建的提交后缓存清理
        Set<Long> deptIds = sysUserDeptService.bindContext(userId, updateDTO.getDepartments(), orgIds);
        sysUserPositionService.bindContext(userId, updateDTO.getPositions(), deptIds);
        operationLog.update(userId, null)
            .record("system.operation.user.context");
        return expectedVersion + 1;
    }

    /**
     * 更新当前登录用户资料：仅覆盖昵称、真实姓名、性别；邮箱和手机号在账号安全中验证后才写入，账号/密码/状态等敏感字段不变
     *
     * @param updateDTO 当前用户资料更新请求对象
     * @return {@link SysUserVO} 更新后的用户资料
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @BizTransactional
    public SysUserVO updateCurrentProfile(SysUserProfileUpdateDTO updateDTO) {
        // 1. 加载当前用户并核对版本，定向更新允许自助修改的列，不回写登录信息/偏好/签名
        Long userId = UserContextHolder.userId();
        SysUser user = requireUserById(userId);
        int expectedVersion = VersionChecks.assertMatches(user.getVersion(), updateDTO.getVersion());
        VersionChecks.assertUpdated(sysUserRepository.updateProfile(
            userId, updateDTO.getNickname(), updateDTO.getRealName(), updateDTO.getGender(), expectedVersion));

        // 2. 昵称、头像等资料在各工作区的上下文视图里都有，提交后清掉该用户全部范围
        AfterCommitAction.run(() -> userContextCache.evict(userId));
        operationLog.update(userId, user.getAccount())
            .record("system.operation.user.profile");
        return Optional.ofNullable(sysUserRepository.findVOById(userId))
            .orElseThrow(() -> BizException.of(ResultCode.CONCURRENT_UPDATE));
    }

    /**
     * 读取当前用户的手写签名；没有签名或签名文件已删除时仍返回账号当前版本
     *
     * @return {@link SysUserSignatureVO} 当前签名与账号版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    public SysUserSignatureVO getCurrentSignature() {
        SysUser user = requireUserById(UserContextHolder.userId());
        SysFile file = sysFileService.getInternalFile(user.getSignatureFileId(), null);
        SysUserSignatureVO vo = sysUserAssembler.toSignatureVO(file);
        if (vo == null) {
            return new SysUserSignatureVO(null, null, user.getVersion());
        }
        return new SysUserSignatureVO(vo.fileId(), vo.updatedAt(), user.getVersion());
    }

    /**
     * 打开当前用户的签名图片，返回的流由调用方关闭
     *
     * @return {@link FileContentDTO} 签名图片
     * @throws BizException 还没有签名时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    public FileContentDTO getCurrentSignatureContent() {
        SysFile file = findCurrentSignatureFile();
        if (file == null) {
            throw BizException.i18n("system.user.signature.not-found");
        }
        return sysFileService.openInternal(file);
    }

    /**
     * 保存当前用户新写的签名；旧签名文件保留，已办理的审批记录仍显示原签名
     *
     * @param content         PNG 图片内容，大小和声明的类型已由入口检查
     * @param expectedVersion 预期账号乐观锁版本
     * @return {@link SysUserSignatureVO} 新的签名与最新账号版本
     * @throws BizException 文件头不是 PNG 或版本过期时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public SysUserSignatureVO updateCurrentSignature(byte[] content, Integer expectedVersion) {
        // 先核对账号版本，再登记签名文件并按预期版本条件挂接到账号
        Long userId = UserContextHolder.userId();
        SysUser user = requireUserById(userId);
        int matchedVersion = VersionChecks.assertMatches(user.getVersion(), expectedVersion);

        SysFileVO file = sysFileService.createSignature(userId, content);
        VersionChecks.assertUpdated(sysUserRepository.updateSignatureFileId(userId, file.getId(), matchedVersion));
        operationLog.update(userId, user.getAccount())
            .record("system.operation.user.signature-update");
        SysUserSignatureVO vo = sysUserAssembler.toSignatureVO(sysFileService.getInternalFile(file.getId(), null));
        return new SysUserSignatureVO(
            vo == null ? file.getId() : vo.fileId(),
            vo == null ? null : vo.updatedAt(),
            matchedVersion + 1);
    }

    /**
     * 删除当前用户的签名，只清空用户的当前签名，文件保留供已办理的审批记录引用
     *
     * @param expectedVersion 预期账号乐观锁版本
     * @return {@link SysUserSignatureVO} 清空后的签名状态与账号版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @BizTransactional
    public SysUserSignatureVO removeCurrentSignature(Integer expectedVersion) {
        Long userId = UserContextHolder.userId();
        SysUser user = requireUserById(userId);
        int matchedVersion = VersionChecks.assertMatches(user.getVersion(), expectedVersion);
        if (user.getSignatureFileId() == null) {
            return new SysUserSignatureVO(null, null, user.getVersion());
        }
        VersionChecks.assertUpdated(sysUserRepository.updateSignatureFileId(userId, null, matchedVersion));
        operationLog.update(userId, user.getAccount())
            .record("system.operation.user.signature-remove");
        return new SysUserSignatureVO(null, null, matchedVersion + 1);
    }

    /**
     * 读取当前用户签名对应的文件；签名存放在平台工作区，租户身份下也按平台读取
     *
     * @return {@link SysFile} 签名文件，没有签名或文件已删除时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private SysFile findCurrentSignatureFile() {
        Long fileId = requireUserById(UserContextHolder.userId()).getSignatureFileId();
        return sysFileService.getInternalFile(fileId, null);
    }

    /**
     * 设置当前登录用户的主组织
     *
     * @param orgId 目标组织 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @BizTransactional
    public void updateCurrentPrimaryOrg(Long orgId) {
        Long userId = UserContextHolder.userId();
        if (sysUserOrgService.updatePrimaryOrg(userId, orgId)) {
            incrementContextVersion(userId);
            operationLog.update(userId, null).record("system.operation.user.primary-org");
        }
    }

    /**
     * 设置当前登录用户在指定部门的主岗位
     *
     * @param positionId 目标岗位 ID
     * @param deptId     部门 ID，主岗位唯一性按 (userId, deptId) 维度
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @BizTransactional
    public void updateCurrentPrimaryPosition(Long positionId, Long deptId) {
        Long userId = UserContextHolder.userId();
        if (sysUserPositionService.updatePrimaryPosition(userId, positionId, deptId)) {
            incrementContextVersion(userId);
            operationLog.update(userId, null).record("system.operation.user.primary-position");
        }
    }

    /**
     * 主组织或主岗位变更时，在当前事务内递增租户成员或平台用户的版本，提交后清理当前工作区的用户缓存
     *
     * @param userId 用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private void incrementContextVersion(Long userId) {
        Long tenantId = UserContextHolder.tenantId();
        if (tenantId != null) {
            VersionChecks.assertUpdated(sysTenantUserRepository.incrementVersionByTenantAndUser(tenantId, userId));
        } else {
            VersionChecks.assertUpdated(sysUserRepository.incrementVersions(List.of(userId)));
        }
        AfterCommitAction.run(() -> userContextCache.evict(userId, tenantId));
    }

    /**
     * 修改当前登录用户密码
     *
     * @param updateDTO 密码修改请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    @BizTransactional
    public void updatePassword(SysUserPasswordUpdateDTO updateDTO) {
        updatePassword(UserContextHolder.userId(), updateDTO);
    }

    /**
     * 修改指定用户密码
     * <p>
     * 已知风险：新密码是前端 SHA-256 摘要，这里无法按密码策略校验长度和字符要求，见 {@link PasswordSetting}
     *
     * @param userId    用户 ID
     * @param updateDTO 密码修改请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    @BizTransactional
    public void updatePassword(Long userId, SysUserPasswordUpdateDTO updateDTO) {
        // 1. 校验两次新密码一致性
        if (!Objects.equals(updateDTO.getNewPassword(), updateDTO.getConfirmPassword())) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "system.user.password.mismatch");
        }

        // 2. 从 sys_identity.credential 读取凭据并校验旧密码
        SysUser user = requireUserById(userId);
        SysIdentity identity = sysIdentityService.getAccountByUserId(userId);

        if (!passwordEncoder.matches(updateDTO.getOldPassword(), identity.getCredential())) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "system.user.password.old-incorrect");
        }

        // 3. 新密码不得与旧密码相同
        if (passwordEncoder.matches(updateDTO.getNewPassword(), identity.getCredential())) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "system.user.password.same-as-old");
        }

        // 4. 在同一事务中保存新凭据、最近改密时间，并清除强制改密标记
        sysIdentityService.updateAccountCredential(userId, passwordEncoder.encode(updateDTO.getNewPassword()));
        user.setLastPasswordUpdateTime(Instant.now());
        user.setPasswordChangeRequired(0);
        // 5. 持久化改密状态并吊销现有登录和代入会话，并发冲突时整事务回滚
        finishPasswordUpdate(userId, user, "system.operation.user.password-change");
    }

    /**
     * 管理员重置指定用户密码（不验证旧密码，重置后撤销现有登录态）
     *
     * @param userId      用户 ID
     * @param newPassword 新密码（前端 SHA-256 哈希值）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    @BizTransactional
    public void resetPassword(Long userId, String newPassword) {
        // 1. 按工作区核对受保护账号和目标用户的凭据维护权限
        assertProtectedAdminOperable(userId);
        assertTenantCredentialOperable(userId);
        assertPlatformCredentialOperable(userId);
        SysUser user = requireUserById(userId);

        // 2. 保存新凭据与改密时间，平台策略要求重置后改密时设置标记
        sysIdentityService.updateAccountCredential(userId, passwordEncoder.encode(newPassword));
        user.setLastPasswordUpdateTime(Instant.now());
        PasswordSetting policy = currentPasswordPolicy();
        if (policy != null && policy.requireChangeAfterReset()) {
            user.setPasswordChangeRequired(1);
        }
        // 3. 持久化改密状态并吊销现有登录和代入会话，并发冲突时整事务回滚
        finishPasswordUpdate(userId, user, "system.operation.user.password-reset");
    }

    /**
     * 保存改密后的用户状态并吊销全部登录和代入会话，最后写入操作日志
     *
     * @param userId          目标用户 ID
     * @param user            已更新改密时间和强制改密标记的用户实体
     * @param operationLogKey 操作日志文案键
     * @throws BizException 用户记录发生并发修改时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private void finishPasswordUpdate(Long userId, SysUser user,
                                      @PropertyKey(resourceBundle = "i18n.messages") String operationLogKey) {
        // 用户记录被并发修改时整个事务回滚，不会出现凭据已更换、修改时间却没记下的情况
        VersionChecks.assertUpdated(sysUserRepository.update(user));
        sysLoginSessionService.revokeAllByUser(userId, LoginSessionRevokeReason.PASSWORD_CHANGED);
        sysImpersonationSessionService.terminateAllByTargetUser(userId);
        operationLog.update(userId, user.getAccount())
            .record(operationLogKey);
    }

    /**
     * 查询用户各登录方式的连续失败次数和剩余锁定时长，只在平台后台使用
     * 账号始终返回，邮箱和手机号只返回已验证的；登录时输错账号名的尝试计在别的登录身份上，不在结果里
     *
     * @param userId 用户 ID
     * @return {@link List} 账号、邮箱、手机号依次排列的锁定状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public List<SysUserLoginLockVO> listLoginLocks(Long userId) {
        WorkspaceContextGuard.assertPlatform();
        requireUserById(userId);
        return sysIdentityRepository.findVerifiedByUserIds(List.of(userId), LOGIN_LOCK_IDENTITY_TYPES).stream()
            .sorted(Comparator.comparingInt(identity -> LOGIN_LOCK_IDENTITY_TYPES.indexOf(identity.getIdentityType())))
            .map(identity -> SysUserLoginLockVO.builder()
                .identityType(identity.getIdentityType())
                .failureCount(loginLockManager.getFailureCount(loginFailureSubject(identity)))
                .lockRemainingSeconds(loginLockManager.getLockRemainingSeconds(loginFailureSubject(identity)))
                .build())
            .toList();
    }

    /**
     * 仅平台管理员可解除全局登录锁定，同时清除账号、邮箱和手机号的锁定及失败计数
     *
     * @param userId 用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    public void unlockLogin(Long userId) {
        // 1. 只在平台后台操作；内置 admin 只能由本人解锁，避免他人反复清零失败次数后继续尝试密码
        WorkspaceContextGuard.assertPlatform();
        assertProtectedAdminOperable(userId);
        SysUser user = requireUserById(userId);

        // 2. 按登录时的计数规则逐个清除各登录方式的锁定和失败次数
        sysIdentityRepository.findVerifiedByUserIds(List.of(userId), LOGIN_LOCK_IDENTITY_TYPES)
            .forEach(identity -> loginLockManager.unlock(loginFailureSubject(identity)));
        operationLog.update(userId, user.getAccount())
            .record("system.operation.user.login-unlock");
    }

    /**
     * 按登录时的计数规则算出某个登录方式的失败计数身份
     *
     * @param identity 已验证的账号、邮箱或手机号身份
     * @return {@link String} 登录身份
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private static String loginFailureSubject(SysIdentity identity) {
        return SysIdentityService.buildLoginFailureSubject(identity.getIdentityType(), identity.getIdentifier());
    }

    /**
     * 切换用户启用 / 禁用状态
     *
     * @param userId 用户 ID
     * @param status 目标状态：0-禁用 1-启用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @BizTransactional
    public void updateStatus(Long userId, Integer status) {
        // 1. 前置校验受保护管理员和状态参数；全局状态只在平台维护，租户内启停改的是成员关系
        WorkspaceContextGuard.assertPlatform();
        assertProtectedAdminOperable(userId);
        if (CommonStatus.isInvalid(status)) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "common.status.invalid");
        }

        // 2. 确认用户存在，目标状态与当前一致时直接返回
        SysUser user = requireUserById(userId);
        if (Objects.equals(user.getStatus(), status)) {
            return;
        }

        // 3. 保存新状态
        user.setStatus(status);
        VersionChecks.assertUpdated(sysUserRepository.update(user));

        // 4. 禁用时提交后撤销登录态，启用时仅清理缓存，待下次登录刷新权限
        revokeOrEvictAfterCommit(userId, status);
        operationLog.update(userId, user.getAccount())
            .record("system.operation.user.status");
    }

    /**
     * 创建用户
     *
     * @param createDTO 创建请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @BizTransactional
    public Long create(SysUserCreateDTO createDTO) {
        // 1. 按 NFKC 规范化登录账号并检查格式，写入前确认规范化后的账号尚未被占用
        String account = IdentityType.normalizeAccount(createDTO.getAccount());
        if (account == null) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "system.identity.account.invalid");
        }
        if (sysIdentityService.existsAccountIdentifier(account)) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "system.user.account.already-exists", account);
        }

        // 2. 保存用户基本资料，account 同时写入 sys_user 供展示，密码不写入用户表
        SysUser user = toCreateEntity(createDTO);
        user.setAccount(account);
        try {
            sysUserRepository.save(user);
        } catch (DuplicateKeyException ex) {
            // 数据库唯一索引负责拦截并发创建的同名账号
            throw BizException.i18n(ResultCode.BAD_REQUEST, "system.user.account.already-exists", account);
        }

        // 3. 凭据只写入 sys_identity，账号登录身份与用户绑定
        sysIdentityService.createAccountIdentity(user.getId(), account, passwordEncoder.encode(createDTO.getPassword()));

        // 4. 当前工作区已配置内置普通用户角色时，尝试为新用户绑定
        assignDefaultRole(user.getId());
        operationLog.create(user.getId(), user.getAccount())
            .record("system.operation.user.create");
        return user.getId();
    }

    /**
     * 更新用户
     *
     * @param updateDTO 更新请求对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @BizTransactional
    public void update(SysUserUpdateDTO updateDTO) {
        // 1. 受保护管理员断言；租户工作区只能修改只属于本租户的账号，全局状态不随资料修改
        assertProtectedAdminOperable(updateDTO.getId());
        if (UserContextHolder.session().isTenant()) {
            tenantMemberGuard.assertCurrentTenantMember(updateDTO.getId());
            tenantMemberGuard.assertExclusiveToCurrentTenant(updateDTO.getId());
            updateDTO.setStatus(null);
        }

        // 2. 编辑表单显示的是掩码后的邮箱和手机号，原样提交时按未修改处理，不覆盖原值
        SysUser current = requireUserById(updateDTO.getId());
        keepMaskedContacts(updateDTO, current);

        // 3. 保存资料；改动了已验证的邮箱或手机号时，同一事务内解除原身份，新值按未验证处理
        SysUser user = toUpdateEntity(updateDTO);
        VersionChecks.assertUpdated(sysUserRepository.update(user));
        removeChangedContactIdentity(current, IdentityType.EMAIL, updateDTO.getEmail());
        removeChangedContactIdentity(current, IdentityType.PHONE, updateDTO.getPhone());

        // 4. 用户基础信息变更后，等事务提交再按状态撤销登录态或只清理缓存
        Long targetUserId = updateDTO.getId();
        revokeOrEvictAfterCommit(targetUserId, updateDTO.getStatus());
        operationLog.update(targetUserId, current.getAccount())
            .record("system.operation.user.update");
    }

    /**
     * 事务提交后按目标状态处理登录态和缓存：禁用时撤销全部登录会话，其余情况仅清理用户缓存
     *
     * @param userId       目标用户 ID
     * @param targetStatus 更新后的目标状态值，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private void revokeOrEvictAfterCommit(Long userId, Integer targetStatus) {
        boolean revokeSessions = CommonStatus.DISABLED.matches(targetStatus);
        AfterCommitAction.run(() -> {
            if (revokeSessions) {
                sessionRevocationManager.revokeUserSessions(userId);
            } else {
                userContextCache.evict(userId);
            }
        });
    }

    /**
     * 用户验证邮箱或手机号后，把联系方式改成验证过的值；解绑时清空
     * <p>
     * 由身份绑定流程在写入登录身份的同一事务内调用，保持联系方式与身份一致
     *
     * @param userId       用户 ID
     * @param identityType 邮箱或手机号
     * @param value        验证过的地址；解绑时为空
     * @throws BizException 用户不存在、身份类型不是联系方式或并发修改时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @BizTransactional
    public void updateVerifiedContact(Long userId, IdentityType identityType, String value) {
        SysUser user = requireUserById(userId);
        // 空值不会写入，清空时写空字符串
        String contact = StringUtils.defaultString(value);
        switch (identityType) {
            case EMAIL -> user.setEmail(contact);
            case PHONE -> user.setPhone(contact);
            case ACCOUNT, WECOM, FEISHU, DINGTALK, WECHAT ->
                throw BizException.i18n(ResultCode.BAD_REQUEST, "system.identity.type.unsupported");
        }
        VersionChecks.assertUpdated(sysUserRepository.update(user));
        AfterCommitAction.run(() -> userContextCache.evict(userId));
    }

    /**
     * 管理员解除用户已验证的邮箱、手机号或扫码平台账号，处理员工换号或离职；联系方式保留，之后显示为未验证
     *
     * @param userId       用户 ID
     * @param identityType 邮箱、手机号或扫码平台
     * @throws BizException 用户不存在、不能操作该用户、身份类型不可解除或尚未绑定时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @BizTransactional
    public void removeIdentity(Long userId, IdentityType identityType) {
        // 1. 受保护管理员断言；登录方式全局只有一份，租户工作区只能处理只属于本租户的账号
        assertProtectedAdminOperable(userId);
        if (UserContextHolder.session().isTenant()) {
            tenantMemberGuard.assertCurrentTenantMember(userId);
            tenantMemberGuard.assertExclusiveToCurrentTenant(userId);
        }
        SysUser user = requireUserById(userId);

        // 2. 解除身份并写入操作日志，提交后清理该用户的上下文缓存
        SysIdentity removed = sysIdentityService.unbind(userId, identityType);
        operationLog.update(userId, user.getAccount())
            .record("system.user.log.identity-removed", SysIdentityService.typeName(identityType),
                SysIdentityService.displayValue(removed));
        AfterCommitAction.run(() -> userContextCache.evict(userId));
    }

    /**
     * 批量删除用户
     *
     * @param ids 用户 ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    @Override
    @BizTransactional
    public void remove(Collection<Long> ids) {
        // 删除全局用户只在平台进行，租户内删除改为移出成员关系
        WorkspaceContextGuard.assertPlatform();
        if (ObjectUtils.isEmpty(ids)) {
            return;
        }
        // 1. 一次查出待删用户，两项校验共用同一批数据，避免按 ID 逐条查库
        List<SysUser> users = sysUserRepository.findByIds(ids);

        // 2. 校验受保护账号，admin 仅本人可变更，且内置 admin 不允许删除
        users.forEach(user -> {
            userGuard.assertProtectedAdminOperable(user);
            user.assertRemovable();
        });

        // 3. 删除用户并释放其全部登录身份，事务内固定用户 ID 快照，提交后再撤销其全部登录态
        sysUserRepository.removeByIds(ids);
        sysIdentityService.removeByUserIds(ids);
        users.forEach(user -> operationLog.delete(user.getId(), user.getAccount())
            .record("system.operation.user.remove"));
        Set<Long> userIdsToRevoke = Set.copyOf(ids);
        AfterCommitAction.run(() -> sessionRevocationManager.revokeUserSessions(userIdsToRevoke));
    }

    /**
     * 编辑表单提交的邮箱或手机号与原值的掩码一致时，说明没有改动，置空后不写入
     *
     * @param updateDTO 更新请求对象
     * @param current   修改前的用户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private static void keepMaskedContacts(SysUserUpdateDTO updateDTO, SysUser current) {
        if (isMaskedEcho(SensitiveType.EMAIL, current.getEmail(), updateDTO.getEmail())) {
            updateDTO.setEmail(null);
        }
        if (isMaskedEcho(SensitiveType.PHONE, current.getPhone(), updateDTO.getPhone())) {
            updateDTO.setPhone(null);
        }
    }

    /**
     * 判断提交值是否与原值的掩码一致
     *
     * @param type      脱敏类型
     * @param stored    原值
     * @param submitted 提交值
     * @return {@code boolean} 提交值等于原值的掩码且与原值不同时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private static boolean isMaskedEcho(SensitiveType type, String stored, String submitted) {
        return StringUtils.isNotBlank(stored) && !Objects.equals(stored, submitted)
            && Objects.equals(type.mask(stored), submitted);
    }

    /**
     * 管理员改了已验证的邮箱或手机号时解除原身份，并写入操作日志；未提交或统一格式后与身份一致时不处理
     *
     * @param current      修改前的用户
     * @param identityType 邮箱或手机号
     * @param submitted    提交的联系方式，为空表示未修改
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private void removeChangedContactIdentity(SysUser current, IdentityType identityType, String submitted) {
        if (submitted == null) {
            return;
        }
        SysIdentity identity = sysIdentityRepository.findByUserIdAndType(current.getId(), identityType);
        if (identity == null || Objects.equals(identity.getIdentifier(), identityType.normalize(submitted))) {
            return;
        }
        sysIdentityService.unbind(current.getId(), identityType);
        operationLog.update(current.getId(), current.getAccount())
            .record("system.user.log.identity-removed-by-contact-change", SysIdentityService.typeName(identityType),
                SysIdentityService.mask(identityType, identity.getIdentifier()));
    }

    /**
     * 校验当前登录用户是否允许操作受保护的 admin 账号
     *
     * @param userId 目标用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void assertProtectedAdminOperable(Long userId) {
        if (userId == null) {
            return;
        }
        userGuard.assertProtectedAdminOperable(sysUserRepository.findById(userId));
    }

    /**
     * 租户工作区下校验能否重置目标用户的全局凭据：必须是本租户成员、账号只属于本租户，且不是租户所有者；平台工作区不限制
     *
     * @param userId 目标用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void assertTenantCredentialOperable(Long userId) {
        if (!UserContextHolder.session().isTenant()) {
            return;
        }
        tenantMemberGuard.assertCurrentTenantMember(userId);
        tenantMemberGuard.assertExclusiveToCurrentTenant(userId);
        // 所有者密码只能由本人修改，避免其他管理员借重置密码接管租户
        tenantMemberGuard.assertNotTenantOwner(UserContextHolder.tenantId(), userId);
    }

    /**
     * 在平台后台重置持有特权平台角色的账号时，校验操作者是否为平台管理员
     * 受保护的内置账号另由 {@link UserGuard} 校验
     *
     * @param userId 目标用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private void assertPlatformCredentialOperable(Long userId) {
        if (UserContextHolder.session().isTenant() || userId == null) {
            return;
        }
        if (userGuard.isCurrentPlatformAdmin() || !sysRoleRepository.existsPlatformRoleByUserId(userId)) {
            return;
        }
        log.warn("平台非管理员尝试重置特权平台账号密码，已拒绝: operatorUserId={}, targetUserId={}",
            UserContextHolder.userId(), userId);
        throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "system.user.password.reset-privileged-forbidden");
    }

    /**
     * 给新建用户绑定默认普通用户角色
     *
     * @param userId 用户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private void assignDefaultRole(Long userId) {
        Long roleId = sysRoleService.getIdByCode(RoleCode.COMMON_USER.getCode());
        if (roleId == null) {
            // 默认角色未初始化属于配置缺失，记录日志便于排查，不阻塞用户创建
            log.warn("默认普通用户角色未初始化，跳过自动授权: userId={} code={}", userId, RoleCode.COMMON_USER.getCode());
            return;
        }
        sysUserRoleService.assignRoleUsers(roleId, List.of(userId), RoleUserAssignType.BIND);
    }

    /**
     * 通过组织关联查询读取当前用户上下文的组织摘要
     *
     * @param userId 用户 ID
     * @return {@link List} 组织摘要列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private List<SysUserContextVO.OrgSummary> buildOrgSummaries(Long userId) {
        return sysUserOrgRepository.findContextSummariesByUserId(userId);
    }

    /**
     * 通过部门关联查询读取当前用户上下文的部门摘要
     *
     * @param userId 用户 ID
     * @return {@link List} 部门摘要列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private List<SysUserContextVO.DeptSummary> buildDeptSummaries(Long userId) {
        return sysUserDeptRepository.findContextSummariesByUserId(userId);
    }

    /**
     * 通过岗位关联查询读取当前用户上下文的岗位摘要
     *
     * @param userId 用户 ID
     * @return {@link List} 岗位摘要列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    private List<SysUserContextVO.PositionSummary> buildPositionSummaries(Long userId) {
        return sysUserPositionRepository.findContextSummariesByUserId(userId);
    }
}
