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

import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.common.util.VersionChecks;
import cn.zclabs.panova.infrastructure.sensitive.SensitiveType;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.domain.entity.SysIdentity;
import cn.zclabs.panova.modules.system.domain.repository.SysIdentityRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;

/**
 * 管理账号、手机号、邮箱和扫码登录身份，密码统一保存在 sys_identity.credential
 * 邮箱和手机号仅在验证后写入
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Service
@RequiredArgsConstructor
public class SysIdentityService {

    /**
     * 中国大陆手机号的 E.164 前缀
     */
    private static final String CN_PHONE_PREFIX = "+86";

    /**
     * 中国大陆手机号的 E.164 长度
     */
    private static final int CN_PHONE_LENGTH = 14;

    /**
     * 第三方账号昵称的最大长度，与 {@code sys_identity.display_name} 一致
     */
    private static final int DISPLAY_NAME_MAX_LENGTH = 128;

    private final SysIdentityRepository sysIdentityRepository;

    /**
     * 掩码显示登录标识：账号和扫码平台的账号标识原样返回；邮箱保留首字符和域名；手机号保留前三位和后四位，+86 号码在国家码后加空格
     *
     * @param identityType 登录身份类型
     * @param identifier   登录标识，可以是未统一格式的联系方式
     * @return {@link String} 掩码后的标识；为空时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public static String mask(IdentityType identityType, String identifier) {
        if (StringUtils.isBlank(identifier)) {
            return null;
        }
        return switch (identityType) {
            case ACCOUNT, WECOM, FEISHU, DINGTALK, WECHAT -> identifier;
            case EMAIL -> SensitiveType.EMAIL.mask(identifier);
            case PHONE -> {
                // 管理员录入的号码可能还不是 E.164 格式，能统一时先统一，按国内习惯显示 +86 138****8000
                String phone = StringUtils.defaultIfBlank(IdentityType.PHONE.normalize(identifier), identifier.strip());
                yield phone.startsWith(CN_PHONE_PREFIX) && phone.length() == CN_PHONE_LENGTH
                    ? "%s %s".formatted(CN_PHONE_PREFIX, SensitiveType.PHONE.mask(phone.substring(CN_PHONE_PREFIX.length())))
                    : SensitiveType.PHONE.mask(phone);
            }
        };
    }

    /**
     * 展示用的登录标识：扫码平台账号优先显示平台昵称，其余按 {@link #mask} 掩码
     *
     * @param identity 登录身份
     * @return {@link String} 展示值；标识为空时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public static String displayValue(SysIdentity identity) {
        String masked = mask(identity.getIdentityType(), identity.getIdentifier());
        return identity.getIdentityType().isOAuth() ? StringUtils.defaultIfBlank(identity.getDisplayName(), masked) : masked;
    }

    /**
     * 登录方式的名称，作为提示和操作日志的参数，渲染时按当前语言取值
     *
     * @param identityType 登录身份类型
     * @return {@link MessageSourceResolvable} 名称，如“手机号”；翻译缺失时用类型名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public static MessageSourceResolvable typeName(IdentityType identityType) {
        String name = identityType == null ? null : identityType.name();
        assert name != null;
        return new DefaultMessageSourceResolvable(new String[]{"system.identity.type.%s".formatted(name)}, name);
    }

    /**
     * 校验身份类型是邮箱或手机号
     *
     * @param identityType 登录身份类型
     * @throws BizException 类型为空或不是邮箱、手机号时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public static void assertContactType(IdentityType identityType) {
        if (identityType == null || !identityType.isContact()) {
            throw unsupportedType();
        }
    }

    /**
     * 校验身份类型是扫码平台
     *
     * @param identityType 登录身份类型
     * @throws BizException 类型为空或不是扫码平台时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    public static void assertOAuthType(IdentityType identityType) {
        if (identityType == null || !identityType.isOAuth()) {
            throw unsupportedType();
        }
    }

    /**
     * 校验身份类型可以绑定和解绑，即邮箱、手机号或扫码平台；账号身份不能解绑
     *
     * @param identityType 登录身份类型
     * @throws BizException 类型为空或是账号身份时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public static void assertBindingType(IdentityType identityType) {
        if (identityType == null || !(identityType.isContact() || identityType.isOAuth())) {
            throw unsupportedType();
        }
    }

    /**
     * 把用户填写的邮箱或手机号统一为存储格式，登录、绑定和发送验证码共用
     *
     * @param identityType 邮箱或手机号
     * @param raw          用户填写的地址
     * @return {@link String} 存储格式的地址
     * @throws BizException 地址格式不正确时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public static String normalizeContact(IdentityType identityType, String raw) {
        String identifier = identityType.normalize(raw);
        if (identifier == null) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, identityType == IdentityType.EMAIL
                ? "system.identity.email.invalid" : "system.identity.phone.invalid");
        }
        return identifier;
    }

    /**
     * 组装登录失败计数与锁定使用的登录身份，按登录方式区分，同一地址的验证码登录与账号登录分开计数
     * 登录校验和管理员解锁共用，两处算出的身份必须一致
     *
     * @param identityType 登录方式
     * @param loginId      登录标识，账号原样传入，邮箱和手机号为存储格式
     * @return {@link String} 登录身份，如 {@code ACCOUNT:admin}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    public static String buildLoginFailureSubject(IdentityType identityType, String loginId) {
        return "%s:%s".formatted(identityType.name(), loginId);
    }

    /**
     * 获取用户的账号（ACCOUNT）身份，不存在时抛出业务异常；用于改密/重置等读写账号凭据的场景，缺失视为数据异常
     *
     * @param userId 用户ID
     * @return {@link SysIdentity} 账号身份
     * @throws BizException 账号身份不存在时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public SysIdentity getAccountByUserId(Long userId) {
        return Optional.ofNullable(sysIdentityRepository.findByUserIdAndType(userId, IdentityType.ACCOUNT))
            .orElseThrow(() -> BizException.i18n("system.identity.missing"));
    }

    /**
     * 查询用户的全部登录身份
     *
     * @param userId 用户ID
     * @return {@link List} 登录身份列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public List<SysIdentity> listByUserId(Long userId) {
        return sysIdentityRepository.findByUserId(userId);
    }

    /**
     * 判断账号（ACCOUNT）登录标识是否已存在
     *
     * @param identifier 登录账号
     * @return {@code boolean} true 表示已存在
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public boolean existsAccountIdentifier(String identifier) {
        return sysIdentityRepository.existsByTypeAndIdentifier(IdentityType.ACCOUNT, identifier);
    }

    /**
     * 为用户创建已验证的账号（{@code ACCOUNT}）身份；先按 NFKC 规范化登录账号，再校验允许的字符和长度
     *
     * @param userId            用户ID
     * @param identifier        登录账号
     * @param encodedCredential 已加密的凭据（BCrypt 哈希）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @BizTransactional
    public void createAccountIdentity(Long userId, String identifier, String encodedCredential) {
        String normalized = IdentityType.normalizeAccount(identifier);
        if (normalized == null) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "system.identity.account.invalid");
        }

        SysIdentity identity = verifiedIdentity(userId, IdentityType.ACCOUNT, normalized, Instant.now());
        identity.setCredential(encodedCredential);
        try {
            sysIdentityRepository.save(identity);
        } catch (DuplicateKeyException ex) {
            // 唯一索引拒绝并发创建的同名账号，并转换为可展示的业务异常
            throw BizException.i18n("system.identity.account.taken");
        }
    }

    /**
     * 更新用户账号（ACCOUNT）身份的凭据密文
     *
     * @param userId            用户ID
     * @param encodedCredential 已加密的新凭据（BCrypt 哈希）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @BizTransactional
    public void updateAccountCredential(Long userId, String encodedCredential) {
        SysIdentity identity = getAccountByUserId(userId);
        identity.setCredential(encodedCredential);
        // 凭据更新须通过乐观锁校验，版本冲突时提示重新读取
        VersionChecks.assertUpdated(sysIdentityRepository.update(identity));
    }

    /**
     * 用户验证通过后写入邮箱或手机号身份；已有同类身份时改为新地址，即换绑
     * <p>
     * 地址已被其他用户验证时由唯一索引拒绝；调用方需要在同一事务内把用户联系方式改成同一个值
     *
     * @param userId       用户ID
     * @param identityType 邮箱或手机号
     * @param identifier   存储格式的新地址
     * @return {@link SysIdentity} 写入后的身份
     * @throws BizException 身份类型不是联系方式、地址已被占用或并发修改时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @BizTransactional
    public SysIdentity bindContact(Long userId, IdentityType identityType, String identifier) {
        // 1. 校验联系方式类型并读取用户现有绑定
        assertContactType(identityType);
        Instant now = Instant.now();
        SysIdentity existing = sysIdentityRepository.findByUserIdAndType(userId, identityType);

        // 2. 首次绑定时新建，已有记录时按乐观锁更新，冲突时转换为地址已被占用
        try {
            if (existing == null) {
                SysIdentity created = verifiedIdentity(userId, identityType, identifier, now);
                sysIdentityRepository.save(created);
                return created;
            }
            existing.setIdentifier(identifier);
            existing.setVerifiedFlag(FlagUtils.toValue(true));
            existing.setVerifiedAt(now);
            VersionChecks.assertUpdated(sysIdentityRepository.update(existing));
            return existing;
        } catch (DuplicateKeyException ex) {
            // 两个唯一索引都可能拦下，地址刚被其他用户验证，或同一用户并发绑定了同一种方式
            throw BizException.i18n("system.identity.contact.taken", typeName(identityType));
        }
    }

    /**
     * 绑定或替换同平台扫码身份，已绑定其他用户时拒绝
     * 已绑定同一平台账号时刷新资料和验证时间，换绑时用新的身份记录替代旧记录
     *
     * @param userId       用户ID
     * @param identityType 扫码平台身份类型
     * @param subject      规范化后的平台账号标识
     * @param displayName  平台账号昵称，可为空
     * @param extra        平台附加标识，可为空
     * @return {@link SysIdentity} 写入后的身份
     * @throws BizException 身份类型不是扫码平台、平台账号已绑定其他用户或并发修改时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    @BizTransactional
    public SysIdentity bindOAuth(Long userId, IdentityType identityType, String subject, String displayName,
                                 Map<String, String> extra) {
        assertOAuthType(identityType);
        // 1. 平台账号已绑定其他用户时拒绝，不替原用户解绑
        SysIdentity owner = sysIdentityRepository.findByTypeAndIdentifier(identityType, subject);
        if (owner != null && !Objects.equals(owner.getUserId(), userId)) {
            throw BizException.i18n("system.identity.oauth.taken", typeName(identityType));
        }

        // 2. 已绑定同一平台账号时，更新昵称、附加标识和验证时间
        String name = StringUtils.abbreviate(StringUtils.trimToNull(displayName), DISPLAY_NAME_MAX_LENGTH);
        String extraJson = ObjectUtils.isEmpty(extra) ? null : JsonUtils.toJson(extra);
        Instant now = Instant.now();
        if (owner != null) {
            owner.setDisplayName(name);
            owner.setExtra(extraJson);
            owner.setVerifiedAt(now);
            VersionChecks.assertUpdated(sysIdentityRepository.update(owner));
            return owner;
        }

        // 3. 换绑时删除原身份，再写入新的平台账号；并发绑定同一平台账号时由唯一索引拒绝
        SysIdentity previous = sysIdentityRepository.findByUserIdAndType(userId, identityType);
        if (previous != null) {
            sysIdentityRepository.remove(previous.getId());
        }
        SysIdentity created = verifiedIdentity(userId, identityType, subject, now);
        created.setDisplayName(name);
        created.setExtra(extraJson);
        try {
            sysIdentityRepository.save(created);
        } catch (DuplicateKeyException ex) {
            throw BizException.i18n("system.identity.oauth.taken", typeName(identityType));
        }
        return created;
    }

    /**
     * 解除用户的邮箱、手机号或扫码平台身份；账号身份不能解除，用户只剩一种登录方式时也不能解除
     *
     * @param userId       用户ID
     * @param identityType 邮箱、手机号或扫码平台
     * @return {@link SysIdentity} 解除前的身份，供调用方通知原地址和记录日志
     * @throws BizException 身份类型是账号、尚未绑定或只剩这一种登录方式时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @BizTransactional
    public SysIdentity unbind(Long userId, IdentityType identityType) {
        assertBindingType(identityType);
        SysIdentity identity = Optional.ofNullable(sysIdentityRepository.findByUserIdAndType(userId, identityType))
            .orElseThrow(() -> BizException.i18n("system.identity.not-bound"));
        // 即使账号身份数据异常，也不能解绑最后一种登录方式
        if (sysIdentityRepository.countByUserId(userId) <= 1) {
            throw BizException.i18n("system.identity.last-method");
        }
        sysIdentityRepository.remove(identity.getId());
        return identity;
    }

    /**
     * 批量删除指定用户的全部登录身份，供用户删除流程在同一事务内释放账号、邮箱、手机号和扫码绑定
     *
     * @param userIds 用户 ID 集合，空集合不执行删除
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @BizTransactional
    public void removeByUserIds(Collection<Long> userIds) {
        if (ObjectUtils.isEmpty(userIds)) {
            return;
        }
        sysIdentityRepository.removeByUserIds(userIds);
    }

    /**
     * 创建已验证、已启用的登录身份，账号、联系方式和扫码平台写入时共用
     *
     * @param userId       用户ID
     * @param identityType 身份类型
     * @param identifier   身份标识
     * @param verifiedAt   验证时间
     * @return {@link SysIdentity} 已验证、已启用的登录身份
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private static SysIdentity verifiedIdentity(Long userId, IdentityType identityType,
                                                String identifier, Instant verifiedAt) {
        return SysIdentity.builder()
            .userId(userId)
            .identityType(identityType)
            .identifier(identifier)
            .verifiedFlag(FlagUtils.toValue(true))
            .verifiedAt(verifiedAt)
            .status(CommonStatus.ENABLED.getCode())
            .build();
    }

    /**
     * 身份类型不支持当前操作
     *
     * @return {@link BizException} 参数错误
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private static BizException unsupportedType() {
        return BizException.i18n(ResultCode.BAD_REQUEST, "system.identity.type.unsupported");
    }
}
