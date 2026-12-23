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
import cn.zclabs.panova.infrastructure.security.verifycode.VerifyCodeChannel;
import cn.zclabs.panova.infrastructure.security.verifycode.VerifyCodeManager;
import cn.zclabs.panova.infrastructure.security.verifycode.VerifyCodePurpose;
import cn.zclabs.panova.infrastructure.web.IpUtils;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.modules.system.application.assembler.SysSettingAssembler;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysVerifyCodeSendVO;
import cn.zclabs.panova.modules.system.domain.setting.VerifyCodeSetting;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysAuthMessageSceneProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Objects;

/**
 * 提供登录、绑定和身份验证共用的验证码发送与校验
 * 按平台策略限流，消息保存到平台工作区以隔离租户管理员
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-05
 */
@Service
@RequiredArgsConstructor
public class SysVerifyCodeService {

    /**
     * 验证码消息的业务键模板，每次发送都是一条新消息
     */
    private static final String BIZ_KEY_TEMPLATE = "verify-code:%s";

    private final VerifyCodeManager verifyCodeManager;

    private final SysMessageSceneService sysMessageSceneService;
    private final SysMessageService sysMessageService;
    private final SysSettingValueService sysSettingValueService;

    private final SysSettingAssembler sysSettingAssembler;

    /**
     * 为已登录用户签发并发送验证码，用于绑定身份和二次验证
     *
     * @param purpose      用途
     * @param identityType 邮箱或手机号
     * @param address      存储格式的接收地址
     * @param ownerUserId  验证码所属用户
     * @return {@link SysVerifyCodeSendVO} 掩码地址、重发等待秒数和有效期
     * @throws BizException 渠道不可用、发送过于频繁或次数达到上限时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    public SysVerifyCodeSendVO send(VerifyCodePurpose purpose, IdentityType identityType, String address, Long ownerUserId) {
        return issue(purpose, identityType, address, ownerUserId, true);
    }

    /**
     * 向已绑定可用账号的地址发送登录验证码
     * 未绑定地址仍签发并计数但不发送，避免泄露注册状态
     *
     * @param identityType 邮箱或手机号
     * @param address      存储格式的接收地址
     * @param registered   地址是否绑定了已验证且启用的身份
     * @return {@link SysVerifyCodeSendVO} 掩码地址、重发等待秒数和有效期
     * @throws BizException 渠道不可用、发送过于频繁或次数达到上限时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    public SysVerifyCodeSendVO sendLoginCode(IdentityType identityType, String address, boolean registered) {
        return issue(VerifyCodePurpose.LOGIN, identityType, address, null, registered);
    }

    /**
     * 签发验证码，按需发送
     *
     * @param purpose      用途
     * @param identityType 邮箱或手机号
     * @param address      存储格式的接收地址
     * @param ownerUserId  验证码所属用户，登录时为空
     * @param deliver      是否发送消息
     * @return {@link SysVerifyCodeSendVO} 掩码地址、重发等待秒数和有效期
     * @throws BizException 渠道不可用、发送过于频繁或次数达到上限时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private SysVerifyCodeSendVO issue(VerifyCodePurpose purpose, IdentityType identityType, String address,
                                      Long ownerUserId, boolean deliver) {
        // 1. 渠道不可用时不签发，避免占用重发间隔和每日次数
        MessageChannel channel = messageChannel(identityType);
        assertDeliverable(channel);

        // 2. 按平台策略签发，频率或次数超限时提示还要等多久
        VerifyCodeSetting setting = sysSettingValueService.getPlatformVerifyCodeSetting();
        VerifyCodeManager.IssueResult issued = verifyCodeManager.issue(target(purpose, identityType, address, ownerUserId),
            IpUtils.getClientIp(), sysSettingAssembler.toLimits(setting));
        if (!issued.issued()) {
            throw switch (issued.status()) {
                case TOO_FREQUENT -> BizException.i18n("auth.verify-code.too-frequent", issued.retryAfterSeconds());
                case TARGET_LIMITED -> BizException.i18n("auth.verify-code.target-limited",
                    SysIdentityService.typeName(identityType), retryAfterHours(issued.retryAfterSeconds()));
                default ->
                    BizException.i18n("auth.verify-code.ip-limited", retryAfterHours(issued.retryAfterSeconds()));
            };
        }

        // 3. 在平台工作区写入消息，由消息中心异步发送
        SysVerifyCodeSendVO sent = SysVerifyCodeSendVO.builder()
            .maskedTarget(SysIdentityService.mask(identityType, address))
            .resendSeconds(setting.resendSeconds())
            .ttlMinutes(setting.ttlMinutes())
            .build();
        if (!deliver) {
            return sent;
        }
        MessageSendCommandDTO command = MessageSendCommandDTO.of(SysAuthMessageSceneProvider.VERIFY_CODE)
            .bizKey(BIZ_KEY_TEMPLATE.formatted(UuidUtils.compactUuid()))
            .variable("code", issued.code())
            .variable("purpose", purpose.name())
            .variable("ttlMinutes", setting.ttlMinutes())
            .receiver(channel, address, null)
            .channels(channel);
        UserContextHolder.callInPlatform(() -> sysMessageService.send(command));
        return sent;
    }

    /**
     * 校验验证码，不通过时抛出异常；通过后验证码立即作废
     *
     * @param purpose      用途
     * @param identityType 邮箱或手机号
     * @param address      存储格式的接收地址
     * @param ownerUserId  验证码所属用户，登录时为空
     * @param code         用户提交的验证码
     * @throws BizException 验证码错误、过期或输错次数用完时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    public void check(VerifyCodePurpose purpose, IdentityType identityType, String address, Long ownerUserId, String code) {
        VerifyCodeManager.CheckResult result = verify(purpose, identityType, address, ownerUserId, code);
        if (result != VerifyCodeManager.CheckResult.PASSED) {
            throw rejection(result);
        }
    }

    /**
     * 校验验证码并返回结果，不抛出异常；通过后验证码立即作废
     * <p>
     * 验证码登录要先累计失败次数再决定提示锁定还是验证码错误，所以由调用方处理未通过的情况
     *
     * @param purpose      用途
     * @param identityType 邮箱或手机号
     * @param address      存储格式的接收地址
     * @param ownerUserId  验证码所属用户，登录时为空
     * @param code         用户提交的验证码
     * @return {@link VerifyCodeManager.CheckResult} 校验结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    public VerifyCodeManager.CheckResult verify(VerifyCodePurpose purpose, IdentityType identityType, String address,
                                                Long ownerUserId, String code) {
        return verifyCodeManager.check(target(purpose, identityType, address, ownerUserId), code);
    }

    /**
     * 未通过时给用户的提示
     *
     * @param result 未通过的校验结果
     * @return {@link BizException} 验证码错误、已失效或输错次数用完的提示
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    public static BizException rejection(VerifyCodeManager.CheckResult result) {
        return BizException.i18n(ResultCode.CAPTCHA_INVALID, switch (result) {
            case MISMATCH -> "auth.verify-code.mismatch";
            case EXHAUSTED -> "auth.verify-code.exhausted";
            default -> "auth.verify-code.expired";
        });
    }

    /**
     * 每日次数达到上限后还要等的小时数，向上取整，至少 1 小时
     *
     * @param retryAfterSeconds 计数窗口的剩余秒数
     * @return {@code long} 提示用的小时数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private static long retryAfterHours(long retryAfterSeconds) {
        return Math.max(1L, Math.ceilDiv(retryAfterSeconds, Duration.ofHours(1).toSeconds()));
    }

    /**
     * 确认平台的验证码场景当前能通过该渠道发送
     *
     * @param channel 邮件或短信
     * @throws BizException 场景停用、渠道未开启或没有可用账号时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private void assertDeliverable(MessageChannel channel) {
        boolean usable = UserContextHolder.callInPlatform(() -> sysMessageSceneService.getRuntimeScene(SysAuthMessageSceneProvider.VERIFY_CODE.code()).usableChannels()
            .contains(channel));
        if (!usable) {
            throw BizException.i18n("auth.verify-code.unavailable.%s".formatted(channel.name()));
        }
    }

    /**
     * 组装验证码目标
     *
     * @param purpose      用途
     * @param identityType 邮箱或手机号
     * @param address      存储格式的接收地址
     * @param ownerUserId  验证码所属用户，登录时为空
     * @return {@link VerifyCodeManager.Target} 验证码目标
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    private static VerifyCodeManager.Target target(VerifyCodePurpose purpose, IdentityType identityType, String address,
                                                   Long ownerUserId) {
        VerifyCodeChannel channel = identityType == IdentityType.EMAIL ? VerifyCodeChannel.EMAIL : VerifyCodeChannel.SMS;
        return new VerifyCodeManager.Target(purpose, channel, address, Objects.toString(ownerUserId, null));
    }

    /**
     * 邮箱对应邮件，手机号对应短信
     *
     * @param identityType 邮箱或手机号
     * @return {@link MessageChannel} 发送渠道
     * @throws BizException 身份类型不是邮箱或手机号时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    static MessageChannel messageChannel(IdentityType identityType) {
        return switch (identityType) {
            case EMAIL -> MessageChannel.EMAIL;
            case PHONE -> MessageChannel.SMS;
            case ACCOUNT, WECOM, FEISHU, DINGTALK, WECHAT ->
                throw BizException.i18n(ResultCode.BAD_REQUEST, "system.identity.type.unsupported");
        };
    }
}
