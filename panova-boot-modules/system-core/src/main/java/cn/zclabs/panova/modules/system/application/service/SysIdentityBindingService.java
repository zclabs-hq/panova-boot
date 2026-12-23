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
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.token.StepUpTokenManager;
import cn.zclabs.panova.infrastructure.security.verifycode.VerifyCodePurpose;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.enums.IdentityStatus;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.modules.system.application.dto.identity.*;
import cn.zclabs.panova.modules.system.application.guard.TenantMemberGuard;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysVerifyCodeSendVO;
import cn.zclabs.panova.modules.system.controller.vo.identity.SysIdentityStatusVO;
import cn.zclabs.panova.modules.system.controller.vo.identity.SysIdentityValueVO;
import cn.zclabs.panova.modules.system.controller.vo.identity.SysStepUpVO;
import cn.zclabs.panova.modules.system.controller.vo.oauth.SysOAuthAuthorizeVO;
import cn.zclabs.panova.modules.system.domain.entity.SysIdentity;
import cn.zclabs.panova.modules.system.domain.entity.SysLoginSession;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysIdentityRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysAuthMessageSceneProvider;
import cn.zclabs.panova.plugins.oauth.login.api.dto.OAuthUserProfileDTO;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 处理邮箱、手机号和扫码账号的绑定、换绑及解绑
 * 身份和联系方式在同一事务更新，变更通知发往原地址
 * 身份验证令牌绑定用户和登录会话，代入期间不可验证；扫码绑定在发起时验证，回调使用绑定会话的 state
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-08
 */
@Service
@RequiredArgsConstructor
public class SysIdentityBindingService {

    /**
     * 状态列表中填写地址的登录方式的顺序，扫码平台排在其后
     */
    private static final List<IdentityType> STATUS_ORDER = List.of(IdentityType.ACCOUNT, IdentityType.EMAIL, IdentityType.PHONE);

    /**
     * 变更通知的业务键模板，每次变更都是一条新消息
     */
    private static final String NOTICE_BIZ_KEY_TEMPLATE = "identity-changed:%s";

    private final SysIdentityService sysIdentityService;
    private final SysLoginSessionService sysLoginSessionService;
    private final SysMessageService sysMessageService;
    private final SysOAuthLoginService sysOAuthLoginService;
    private final SysUserService sysUserService;
    private final SysVerifyCodeService sysVerifyCodeService;

    private final SysIdentityRepository sysIdentityRepository;
    private final SysUserRepository sysUserRepository;

    private final OperationLogRecorder operationLog;

    private final StepUpTokenManager stepUpTokenManager;

    private final PasswordEncoder passwordEncoder;

    private final TenantMemberGuard tenantMemberGuard;

    /**
     * 查询当前用户各登录方式的状态
     *
     * @return {@link List} 账号、邮箱、手机号，以及已启用或已绑定的扫码平台的状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    public List<SysIdentityStatusVO> listCurrentStatuses() {
        return listStatuses(UserContextHolder.userId());
    }

    /**
     * 管理员查询指定用户各登录方式的状态；租户工作区只能查看本租户成员
     *
     * @param userId 用户 ID
     * @return {@link List} 账号、邮箱、手机号，以及已启用或已绑定的扫码平台的状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    public List<SysIdentityStatusVO> listUserStatuses(Long userId) {
        tenantMemberGuard.assertCurrentTenantMember(userId);
        return listStatuses(userId);
    }

    /**
     * 返回当前用户自己的完整邮箱或手机号；是本人的联系方式，不要求验证身份
     *
     * @param identityType 邮箱或手机号
     * @return {@link SysIdentityValueVO} 完整地址；已验证时取身份记录，否则取联系方式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    public SysIdentityValueVO getCurrentValue(IdentityType identityType) {
        SysIdentityService.assertContactType(identityType);
        Long userId = UserContextHolder.userId();
        String value = Optional.ofNullable(sysIdentityRepository.findByUserIdAndType(userId, identityType))
            .map(SysIdentity::getIdentifier)
            .orElseGet(() -> StringUtils.trimToNull(contactOf(requireUser(userId), identityType)));
        return SysIdentityValueVO.builder().identityType(identityType).value(value).build();
    }

    /**
     * 向当前用户已验证的邮箱或手机号发送身份验证码
     *
     * @param identityType 邮箱或手机号
     * @return {@link SysVerifyCodeSendVO} 发送结果
     * @throws BizException 该方式还没有验证或验证码发送受限时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    public SysVerifyCodeSendVO sendStepUpCode(IdentityType identityType) {
        SysIdentityService.assertContactType(identityType);
        Long userId = UserContextHolder.userId();
        requireCurrentSession(userId);
        SysIdentity identity = requireVerified(userId, identityType);
        return sysVerifyCodeService.send(VerifyCodePurpose.STEP_UP, identityType, identity.getIdentifier(), userId);
    }

    /**
     * 验证身份：账号方式校验当前密码，邮箱或手机号方式校验验证码；通过后签发绑定当前会话的身份验证令牌
     *
     * @param stepUpDTO 验证身份请求
     * @return {@link SysStepUpVO} 身份验证令牌和剩余有效秒数
     * @throws BizException 当前会话不可用、密码或验证码不正确时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    public SysStepUpVO stepUp(SysIdentityStepUpDTO stepUpDTO) {
        // 1. 身份验证令牌要绑定登录会话，代入请求和已吊销的会话不能确认
        Long userId = UserContextHolder.userId();
        SysLoginSession session = requireCurrentSession(userId);

        // 2. 按验证方式校验密码或验证码
        IdentityType identityType = stepUpDTO.getIdentityType();
        if (identityType == IdentityType.ACCOUNT) {
            if (StringUtils.isBlank(stepUpDTO.getPassword())) {
                throw BizException.i18n(ResultCode.BAD_REQUEST, "auth.login.password.required");
            }
            SysIdentity account = sysIdentityService.getAccountByUserId(userId);
            if (!passwordEncoder.matches(stepUpDTO.getPassword(), account.getCredential())) {
                throw BizException.i18n(ResultCode.BAD_REQUEST, "auth.step-up.password.incorrect");
            }
        } else {
            SysIdentityService.assertContactType(identityType);
            SysIdentity identity = requireVerified(userId, identityType);
            sysVerifyCodeService.check(VerifyCodePurpose.STEP_UP, identityType, identity.getIdentifier(), userId,
                stepUpDTO.getCode());
        }

        // 3. 签发身份验证令牌，有效期内可以连续完成多项操作
        String stepUpToken = stepUpTokenManager.issue(userId, session.getId());
        return SysStepUpVO.builder().stepUpToken(stepUpToken).expiresInSeconds(StepUpTokenManager.TTL.toSeconds()).build();
    }

    /**
     * 向待绑定的新地址发送绑定验证码
     *
     * @param identityType 邮箱或手机号
     * @param sendDTO      身份验证令牌和新地址
     * @return {@link SysVerifyCodeSendVO} 发送结果
     * @throws BizException 未验证身份、地址格式不正确、与当前地址相同、已被其他账号绑定或发送受限时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    public SysVerifyCodeSendVO sendBindCode(IdentityType identityType, SysIdentityCodeSendDTO sendDTO) {
        SysIdentityService.assertContactType(identityType);
        Long userId = UserContextHolder.userId();
        assertStepUpPassed(userId, sendDTO.getStepUpToken());
        String identifier = SysIdentityService.normalizeContact(identityType, sendDTO.getTarget());
        assertBindable(userId, identityType, identifier);
        return sysVerifyCodeService.send(VerifyCodePurpose.BIND, identityType, identifier, userId);
    }

    /**
     * 绑定或换绑邮箱、手机号：校验新地址的验证码后写入身份，并把联系方式改成该值；换绑时通知原地址
     *
     * @param identityType 邮箱或手机号
     * @param bindDTO      身份验证令牌、新地址和验证码
     * @return {@link SysIdentityStatusVO} 绑定后的状态
     * @throws BizException 未验证身份、地址不可绑定或验证码不正确时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @BizTransactional
    public SysIdentityStatusVO bind(IdentityType identityType, SysIdentityBindDTO bindDTO) {
        // 1. 验证身份，统一新地址格式后再检查能否绑定，验证码留到最后校验，避免地址不可用时白白作废
        SysIdentityService.assertContactType(identityType);
        Long userId = UserContextHolder.userId();
        assertStepUpPassed(userId, bindDTO.getStepUpToken());
        String identifier = SysIdentityService.normalizeContact(identityType, bindDTO.getTarget());
        SysIdentity previous = assertBindable(userId, identityType, identifier);
        sysVerifyCodeService.check(VerifyCodePurpose.BIND, identityType, identifier, userId, bindDTO.getCode());

        // 2. 同一事务内写入身份并同步联系方式；地址刚被其他账号绑定时由唯一索引拒绝
        SysIdentity bound = sysIdentityService.bindContact(userId, identityType, identifier);
        sysUserService.updateVerifiedContact(userId, identityType, identifier);

        // 3. 换绑时通知原地址，通知与绑定一起提交
        SysUser user = requireUser(userId);
        if (previous != null) {
            notifyChanged(user, identityType, previous.getIdentifier(), ChangeType.REBIND);
        }
        operationLog.update(userId, user.getAccount())
            .record("system.operation.identity.bind");
        return toStatus(identityType, bound, user);
    }

    /**
     * 获取绑定扫码平台账号的扫码参数；验证身份后签发的 state 只对当前用户和登录会话有效
     *
     * @param identityType 扫码平台身份类型
     * @param authorizeDTO 身份验证令牌
     * @return {@link SysOAuthAuthorizeVO} 扫码参数
     * @throws BizException 未验证身份或平台未启用时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public SysOAuthAuthorizeVO authorizeOAuth(IdentityType identityType, SysIdentityOAuthAuthorizeDTO authorizeDTO) {
        SysIdentityService.assertOAuthType(identityType);
        Long userId = UserContextHolder.userId();
        SysLoginSession session = assertStepUpPassed(userId, authorizeDTO.getStepUpToken());
        return sysOAuthLoginService.authorizeBind(identityType, userId, session.getId(), authorizeDTO.getLoginDevice());
    }

    /**
     * 校验 state 并换取扫码账号后绑定，授权码交换在事务外执行，身份写入单独提交
     *
     * @param identityType 扫码平台身份类型
     * @param bindDTO      授权码和 state
     * @return {@link SysIdentityStatusVO} 绑定后的状态
     * @throws BizException state 无效、换取失败或平台账号已绑定其他用户时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public SysIdentityStatusVO bindOAuth(IdentityType identityType, SysIdentityOAuthBindDTO bindDTO) {
        // 1. state 须由当前用户在当前登录会话中发起，验证身份已在获取扫码参数时完成
        SysIdentityService.assertOAuthType(identityType);
        Long userId = UserContextHolder.userId();
        SysLoginSession session = requireCurrentSession(userId);
        OAuthUserProfileDTO profile = sysOAuthLoginService.exchangeBind(identityType, bindDTO.getCode(), bindDTO.getState(),
            userId, session.getId());

        // 2. 写入身份；平台账号已绑定其他用户时拒绝
        SysIdentity bound = sysIdentityService.bindOAuth(userId, identityType, profile.subject(), profile.displayName(),
            profile.extra());
        operationLog.update(userId, null)
            .record("system.operation.identity.bind");
        return toStatus(identityType, bound, requireUser(userId));
    }

    /**
     * 解绑登录方式：邮箱和手机号删除身份并清空联系方式，通知原地址；扫码平台账号只删除身份
     *
     * @param identityType 邮箱、手机号或扫码平台
     * @param unbindDTO    身份验证令牌
     * @throws BizException 未验证身份、尚未绑定或只剩这一种登录方式时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @BizTransactional
    public void unbind(IdentityType identityType, SysIdentityUnbindDTO unbindDTO) {
        // 1. 验证身份
        SysIdentityService.assertBindingType(identityType);
        Long userId = UserContextHolder.userId();
        assertStepUpPassed(userId, unbindDTO.getStepUpToken());

        // 2. 删除身份；扫码平台账号没有联系方式和通知地址，到此结束
        SysIdentity removed = sysIdentityService.unbind(userId, identityType);
        operationLog.update(userId, null)
            .record("system.operation.identity.unbind");
        if (identityType.isOAuth()) {
            return;
        }

        // 3. 清空联系方式，避免解绑后仍显示为未验证的同一地址
        sysUserService.updateVerifiedContact(userId, identityType, null);

        // 4. 通知原地址，通知与解绑一起提交
        notifyChanged(requireUser(userId), identityType, removed.getIdentifier(), ChangeType.UNBIND);
    }

    /**
     * 按身份记录和联系方式推导各登录方式的状态；扫码平台只列出已启用或已绑定的，平台停用后仍能看到并解绑原有绑定
     *
     * @param userId 用户 ID
     * @return {@link List} 账号、邮箱、手机号，以及已启用或已绑定的扫码平台的状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private List<SysIdentityStatusVO> listStatuses(Long userId) {
        SysUser user = requireUser(userId);
        Map<IdentityType, SysIdentity> identities = sysIdentityService.listByUserId(userId).stream()
            .filter(identity -> identity.getIdentityType() != null)
            .collect(Collectors.toMap(SysIdentity::getIdentityType, Function.identity(), (first, second) -> first));
        SysLoginSession session = sysLoginSessionService.getCurrentActiveSession();
        Set<IdentityType> enabledOAuthTypes = Set.copyOf(sysOAuthLoginService.listEnabledIdentityTypes(
            session == null ? null : session.getLoginDevice()));
        Stream<IdentityType> oauthTypes = IdentityType.oauthTypes().stream()
            .filter(type -> enabledOAuthTypes.contains(type) || identities.containsKey(type));
        return Stream.concat(STATUS_ORDER.stream(), oauthTypes)
            .map(type -> toStatus(type, identities.get(type), user))
            .toList();
    }

    /**
     * 推导一种登录方式的状态：有已验证的身份记录为已验证，只有联系方式为未验证，两处都没有为未绑定；扫码平台没有未验证状态
     *
     * @param identityType 登录方式
     * @param identity     身份记录，可以为空
     * @param user         用户
     * @return {@link SysIdentityStatusVO} 状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static SysIdentityStatusVO toStatus(IdentityType identityType, SysIdentity identity, SysUser user) {
        SysIdentityStatusVO.SysIdentityStatusVOBuilder status = SysIdentityStatusVO.builder().identityType(identityType);
        if (identityType == IdentityType.ACCOUNT) {
            return status.status(IdentityStatus.VERIFIED).maskedValue(user.getAccount())
                .verifiedAt(identity == null ? null : identity.getVerifiedAt())
                .credentialUpdatedAt(user.getLastPasswordUpdateTime()).build();
        }
        if (identity != null && identity.isVerified()) {
            return status.status(IdentityStatus.VERIFIED).maskedValue(SysIdentityService.displayValue(identity))
                .verifiedAt(identity.getVerifiedAt()).build();
        }
        if (identityType.isOAuth()) {
            return status.status(IdentityStatus.UNBOUND).build();
        }
        String contact = contactOf(user, identityType);
        if (StringUtils.isNotBlank(contact)) {
            return status.status(IdentityStatus.UNVERIFIED).maskedValue(SysIdentityService.mask(identityType, contact))
                .build();
        }
        return status.status(IdentityStatus.UNBOUND).build();
    }

    /**
     * 检查新地址能否绑定：不能与当前地址相同，也不能已被其他账号绑定
     *
     * @param userId       当前用户 ID
     * @param identityType 邮箱或手机号
     * @param identifier   存储格式的新地址
     * @return {@link SysIdentity} 当前已绑定的身份，首次绑定时为空
     * @throws BizException 新地址与当前地址相同或已被其他账号绑定时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private SysIdentity assertBindable(Long userId, IdentityType identityType, String identifier) {
        SysIdentity previous = sysIdentityRepository.findByUserIdAndType(userId, identityType);
        if (previous != null && Objects.equals(previous.getIdentifier(), identifier)) {
            throw BizException.i18n("system.identity.contact.unchanged", SysIdentityService.typeName(identityType));
        }
        SysIdentity owner = sysIdentityRepository.findByTypeAndIdentifier(identityType, identifier);
        if (owner != null && !Objects.equals(owner.getUserId(), userId)) {
            throw BizException.i18n("system.identity.contact.taken", SysIdentityService.typeName(identityType));
        }
        return previous;
    }

    /**
     * 校验身份验证令牌属于当前用户和当前登录会话
     *
     * @param userId      当前用户 ID
     * @param stepUpToken 身份验证令牌
     * @return {@link SysLoginSession} 当前登录会话
     * @throws BizException 令牌缺失、过期或不属于当前会话时抛出，业务码为需要验证身份
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private SysLoginSession assertStepUpPassed(Long userId, String stepUpToken) {
        SysLoginSession session = requireCurrentSession(userId);
        if (!stepUpTokenManager.matches(stepUpToken, userId, session.getId())) {
            throw BizException.of(ResultCode.STEP_UP_REQUIRED);
        }
        return session;
    }

    /**
     * 读取当前请求的登录会话，必须属于当前用户
     *
     * @param userId 当前用户 ID
     * @return {@link SysLoginSession} 当前登录会话
     * @throws BizException 代入请求或会话已失效时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private SysLoginSession requireCurrentSession(Long userId) {
        SysLoginSession session = sysLoginSessionService.getCurrentActiveSession();
        if (session == null || !Objects.equals(session.getUserId(), userId)) {
            throw BizException.i18n(ResultCode.FORBIDDEN, "auth.step-up.session-unavailable");
        }
        return session;
    }

    /**
     * 读取当前用户已验证的邮箱或手机号身份
     *
     * @param userId       用户 ID
     * @param identityType 邮箱或手机号
     * @return {@link SysIdentity} 已验证的身份
     * @throws BizException 还没有验证时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private SysIdentity requireVerified(Long userId, IdentityType identityType) {
        return Optional.ofNullable(sysIdentityRepository.findVerifiedByUserIdAndType(userId, identityType))
            .orElseThrow(() -> BizException.i18n("auth.step-up.method.unavailable",
                SysIdentityService.typeName(identityType)));
    }

    /**
     * 读取用户
     *
     * @param userId 用户 ID
     * @return {@link SysUser} 用户
     * @throws BizException 用户不存在时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private SysUser requireUser(Long userId) {
        return Optional.ofNullable(sysUserRepository.findById(userId))
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "system.user.not-found"));
    }

    /**
     * 给换绑或解绑前的原地址发送变更通知；消息记在平台工作区，与本次变更一起提交
     *
     * @param user            用户
     * @param identityType    邮箱或手机号
     * @param originalAddress 原地址
     * @param changeType      换绑或解绑
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private void notifyChanged(SysUser user, IdentityType identityType, String originalAddress, ChangeType changeType) {
        MessageChannel channel = SysVerifyCodeService.messageChannel(identityType);
        MessageSendCommandDTO command = MessageSendCommandDTO.of(SysAuthMessageSceneProvider.IDENTITY_CHANGED)
            .bizKey(NOTICE_BIZ_KEY_TEMPLATE.formatted(UuidUtils.compactUuid()))
            .variable("account", user.getAccount())
            .variable("identityType", identityType.name())
            .variable("changeType", changeType.name())
            .receiver(channel, originalAddress, null)
            .channels(channel);
        UserContextHolder.callInPlatform(() -> sysMessageService.send(command));
    }

    /**
     * 读取用户资料里的邮箱或手机号
     *
     * @param user         用户
     * @param identityType 邮箱或手机号
     * @return {@link String} 联系方式，可能为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static String contactOf(SysUser user, IdentityType identityType) {
        return identityType == IdentityType.EMAIL ? user.getEmail() : user.getPhone();
    }

    /**
     * 登录方式变更类型，作为通知模板的枚举变量
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private enum ChangeType {

        /**
         * 换绑
         */
        REBIND,

        /**
         * 解绑
         */
        UNBIND
    }
}
