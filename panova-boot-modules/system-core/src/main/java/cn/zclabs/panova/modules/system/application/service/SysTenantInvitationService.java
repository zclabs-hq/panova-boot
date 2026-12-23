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
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.ratelimit.RateLimit;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.api.enums.TenantInvitationStatus;
import cn.zclabs.panova.modules.system.api.enums.TenantMemberJoinSource;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantInvitationQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantInvitationVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantInvitation;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantInvitationRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysTenantMessageSceneProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.PropertyKey;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Optional;

/**
 * 管理租户工作区发出的加入邀请，被邀请人接受后才建立成员关系
 * <p>
 * 通过邀请建立的成员关系以 {@link TenantMemberJoinSource#INVITED} 记录来源
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-08
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysTenantInvitationService {

    /**
     * 发出、查询和撤销租户邀请所需的按钮权限
     */
    public static final String INVITE_PERMISSION = "sys:user:invite";

    /**
     * 邀请有效期，单位为天
     */
    static final int INVITATION_TTL_DAYS = 7;

    private final SysTenantInvitationRepository sysTenantInvitationRepository;
    private final SysTenantUserRepository sysTenantUserRepository;

    private final SysTenantService sysTenantService;
    private final SysTenantUserService sysTenantUserService;
    private final SysUserRoleService sysUserRoleService;
    private final SysMessageService sysMessageService;

    private final OperationLogRecorder operationLog;

    /**
     * 按登录标识发出加入当前租户的邀请，两种入口及不同查找方式共用限额
     * 没有符合条件的账号、目标持有平台角色、已是成员或已有待处理邀请时均由接口静默返回成功
     *
     * @param identityType 登录账号、手机号或邮箱
     * @param identifier   受邀人的登录标识
     * @throws BizException 工作区、查找方式或格式不符合要求，或提交超出限额时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @RateLimit(key = "'tenant-invitation:actor:' + #currentUserId", max = 10,
        secondaryKey = "'tenant-invitation:tenant:' + #currentTenantId", secondaryMax = 60,
        resultCode = ResultCode.RATE_LIMIT_EXCEEDED)
    @BizTransactional
    public void inviteByIdentifier(IdentityType identityType, String identifier) {
        // 1. 邀请由当前租户工作区发出，加入的目标也是当前租户
        Long tenantId = WorkspaceContextGuard.assertTenant();

        // 2. 按选定方式查找；手机号和邮箱必须是已验证的登录身份
        Long inviteeId = sysTenantUserService.getUserIdByInvitationIdentifier(identityType, identifier);
        if (inviteeId == null) {
            log.debug("租户邀请未发出，未匹配到可邀请账号: tenantId={}", tenantId);
            return;
        }

        // 3. 平台账号不可受邀，所有查找方式均静默返回，不透露目标角色
        if (sysUserRoleService.hasPlatformRole(inviteeId)) {
            log.debug("租户邀请未发出，目标账号持有平台角色: tenantId={}, inviteeId={}", tenantId, inviteeId);
            return;
        }

        if (sysTenantUserRepository.existsByTenantIdAndUserId(tenantId, inviteeId)
            || sysTenantInvitationRepository.findPendingByTenantIdAndInviteeId(tenantId, inviteeId) != null) {
            log.debug("租户邀请未发出，已是成员或已有待处理邀请: tenantId={}, inviteeId={}", tenantId, inviteeId);
            return;
        }

        // 4. 保存待处理邀请并落盘脱敏受邀标识，唯一索引拒绝并发重复写入
        SysTenantInvitation invitation = SysTenantInvitation.builder()
            .tenantId(tenantId)
            .inviteeUserId(inviteeId)
            .inviteeIdentifier(maskInviteeIdentifier(identityType, identifier))
            .inviterUserId(UserContextHolder.userId())
            .status(TenantInvitationStatus.PENDING.getCode())
            .expireAt(Instant.now().plus(INVITATION_TTL_DAYS, ChronoUnit.DAYS))
            .build();

        try {
            sysTenantInvitationRepository.save(invitation);
        } catch (DuplicateKeyException ex) {
            log.info("租户邀请未发出，并发重复: tenantId={}, inviteeId={}", tenantId, inviteeId);
            return;
        }

        // 5. 登记邀请通知并记录操作日志
        notifyInvitation(invitation);
        String account = identityType == IdentityType.ACCOUNT ? identifier : null;
        operationLog.update(inviteeId, account)
            .record("system.operation.tenant.invite");
    }

    /**
     * 分页查询当前租户发出的邀请；平台身份按传入 {@code tenantId} 指定租户
     *
     * @param queryDTO 过滤条件
     * @return {@link RPage} 邀请分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    public RPage<SysTenantInvitationVO> pageInvitations(SysTenantInvitationQueryDTO queryDTO) {
        Long tenantId = sysTenantUserService.scopedTenantId(queryDTO.getTenantId());
        return sysTenantInvitationRepository.findTenantInvitationPage(queryDTO, tenantId);
    }

    /**
     * 分页查询当前登录用户收到的邀请；待处理的排在前面
     *
     * @param queryDTO 分页参数
     * @return {@link RPage} 邀请分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    public RPage<SysTenantInvitationVO> pageMyInvitations(SysTenantInvitationQueryDTO queryDTO) {
        return sysTenantInvitationRepository.findMyInvitationPage(queryDTO, UserContextHolder.userId());
    }

    /**
     * 统计当前登录用户收到的尚未到期的待处理邀请，范围与个人邀请列表一致
     *
     * @return {@code long} 待处理邀请总数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    public long countMyPendingInvitations() {
        return sysTenantInvitationRepository.countPendingByInviteeUserId(UserContextHolder.userId());
    }

    /**
     * 撤销一条待处理邀请：租户身份只能撤销当前租户的邀请，平台身份可撤销任意租户
     *
     * @param id 邀请 ID
     * @throws BizException 邀请不存在、不是待处理或跨租户越权时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @BizTransactional
    public void cancelInvitation(Long id) {
        SysTenantInvitation invitation = loadOperableInvitation(id);
        if (!invitation.isPending()) {
            throw BizException.i18n("system.tenant-invitation.not-pending");
        }

        finishInvitation(invitation, TenantInvitationStatus.CANCELED, "system.operation.tenant.invite-cancel");
    }

    /**
     * 被邀请人接受有效邀请后建立成员关系；租户须可进入且有成员额度
     *
     * @param id 邀请 ID
     * @throws BizException 邀请不存在、已处理、已过期、租户不可用或配额不足时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void acceptInvitation(Long id) {
        // 1. 只允许被邀请人本人处理待处理且未过期的邀请
        SysTenantInvitation invitation = loadPendingInvitationForInvitee(id);

        // 2. 合并租户状态检查并由成员加入流程一次完成配额与重复成员检查
        SysTenant tenant = sysTenantService.getActiveTenantOrThrow(invitation.getTenantId());

        // 3. 按邀请来源建立成员关系并处理基础角色绑定，再把邀请更新为已接受
        sysTenantUserService.joinWithSource(tenant, invitation.getInviteeUserId(), TenantMemberJoinSource.INVITED);
        finishInvitation(invitation, TenantInvitationStatus.ACCEPTED, "system.operation.tenant.invite-accept");
    }

    /**
     * 被邀请人将有效邀请标记为已拒绝，结束本次邀请
     *
     * @param id 邀请 ID
     * @throws BizException 邀请不存在、不属于当前用户、已处理或已过期时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    @BizTransactional
    public void rejectInvitation(Long id) {
        // 1. 仅被邀请人可以拒绝尚未处理且未过期的邀请
        SysTenantInvitation invitation = loadPendingInvitationForInvitee(id);

        // 2. 记录拒绝状态和处理时间，发生并发更新时按版本冲突处理
        finishInvitation(invitation, TenantInvitationStatus.REJECTED, "system.operation.tenant.invite-reject");
    }

    /**
     * 载入当前登录人收到的待处理邀请，已过期时更新为过期状态并拒绝
     *
     * @param id 邀请 ID
     * @return {@link SysTenantInvitation} 尚未处理且未过期的邀请
     * @throws BizException 邀请不存在、不属于当前用户、已处理或已过期时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    private SysTenantInvitation loadPendingInvitationForInvitee(Long id) {
        SysTenantInvitation invitation = Optional.ofNullable(sysTenantInvitationRepository.findById(id))
            .filter(item -> Objects.equals(item.getInviteeUserId(), UserContextHolder.userId()))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.tenant-invitation.not-found"));
        if (!invitation.isPending()) {
            throw BizException.i18n("system.tenant-invitation.not-pending");
        }
        if (invitation.isExpired(Instant.now())) {
            expireInvitation(invitation);
            throw BizException.i18n("system.tenant-invitation.expired");
        }
        return invitation;
    }

    /**
     * 写入邀请处理结果与处理时间并记录操作日志，并发修改时按版本冲突拒绝
     *
     * @param invitation      待更新的邀请
     * @param status          目标状态
     * @param operationLogKey 操作日志文案键
     * @throws BizException 邀请已被并发更新时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    private void finishInvitation(SysTenantInvitation invitation, TenantInvitationStatus status,
                                  @PropertyKey(resourceBundle = "i18n.messages") String operationLogKey) {
        invitation.setStatus(status.getCode());
        invitation.setHandledAt(Instant.now());
        VersionChecks.assertUpdated(sysTenantInvitationRepository.update(invitation));
        operationLog.update(invitation.getInviteeUserId(), null)
            .record(operationLogKey);
    }

    /**
     * 在当前事务中尝试更新邀请的过期状态和处理时间，调用方随后抛出过期异常
     *
     * @param invitation 待标记的邀请
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    private void expireInvitation(SysTenantInvitation invitation) {
        invitation.setStatus(TenantInvitationStatus.EXPIRED.getCode());
        invitation.setHandledAt(Instant.now());
        sysTenantInvitationRepository.update(invitation);
    }

    /**
     * 载入一条邀请并按工作区校验操作范围：租户身份只能撤销当前租户的邀请
     *
     * @param id 邀请 ID
     * @return {@link SysTenantInvitation} 校验通过的邀请
     * @throws BizException 邀请不存在或跨租户越权时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    private SysTenantInvitation loadOperableInvitation(Long id) {
        SysTenantInvitation invitation = Optional.ofNullable(sysTenantInvitationRepository.findById(id))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.tenant-invitation.not-found"));
        if (UserContextHolder.session().isTenant()
            && !Objects.equals(invitation.getTenantId(), UserContextHolder.tenantId())) {
            log.warn("跨租户撤销邀请被拒绝: currentTenantId={}, tenantId={}, invitationId={}",
                UserContextHolder.tenantId(), invitation.getTenantId(), id);
            throw BizException.i18n(ResultCode.API_PERMISSION_DENIED, "system.tenant-user.maintain.denied");
        }
        return invitation;
    }

    /**
     * 为被邀请人登记租户邀请通知，投递渠道由邀请场景配置决定
     *
     * @param invitation 已保存的邀请
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    private void notifyInvitation(SysTenantInvitation invitation) {
        SysTenant tenant = sysTenantService.getTenantOrThrow(invitation.getTenantId());
        SysUserVO inviter = sysTenantUserService.getUserOrNull(invitation.getInviterUserId());
        MessageSendCommandDTO command = MessageSendCommandDTO.of(SysTenantMessageSceneProvider.TENANT_INVITATION)
            .bizKey("tenant-invitation:%s".formatted(invitation.getId()))
            .sourceId(invitation.getId())
            .variable("tenantName", tenant.getName())
            .variable("inviterName", inviter == null ? Chars.EMPTY : Objects.requireNonNullElse(inviter.getRealName(),
                inviter.getAccount()))
            .variable("expireAt", invitation.getExpireAt().toString())
            .user(invitation.getInviteeUserId());
        sysMessageService.send(command);
    }

    /**
     * 按发起邀请时的查找方式生成脱敏受邀标识，避免后续邀请记录暴露受邀人真实账号或联系方式原文
     *
     * @param identityType 登录账号、手机号或邮箱
     * @param identifier   发起邀请时输入的登录标识
     * @return {@link String} 脱敏后的受邀标识；空白输入返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    static String maskInviteeIdentifier(IdentityType identityType, String identifier) {
        if (identityType == null || StringUtils.isBlank(identifier)) {
            return null;
        }
        return switch (identityType) {
            case EMAIL -> SysIdentityService.mask(IdentityType.EMAIL,
                SysIdentityService.normalizeContact(IdentityType.EMAIL, identifier));
            case PHONE -> SysIdentityService.mask(IdentityType.PHONE, identifier);
            default -> maskAccount(identifier.strip());
        };
    }

    /**
     * 对登录账号打码：1 位全部遮蔽，2 位保留首字符，3 至 4 位保留首尾各 1 位，5 位及以上保留前 2 位与后 2 位
     * 中段统一使用固定星号，避免泄露真实账号全文或精确长度
     *
     * @param account 去除首尾空白的登录账号
     * @return {@link String} 脱敏后的账号文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    static String maskAccount(String account) {
        if (StringUtils.isBlank(account)) {
            return null;
        }
        int length = account.length();
        if (length == 1) {
            return Chars.ASTERISK;
        }
        if (length == 2) {
            return account.charAt(0) + Chars.ASTERISK;
        }
        if (length <= 4) {
            return account.charAt(0) + Chars.MASK + account.charAt(length - 1);
        }
        return account.substring(0, 2) + Chars.MASK + account.substring(length - 2);
    }

}
