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

package cn.zclabs.panova.modules.system.api.enums;

import cn.zclabs.panova.common.enums.ContractEnum;
import cn.zclabs.panova.common.util.EmailUtils;
import cn.zclabs.panova.common.util.PhoneUtils;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * 登录身份类型，sys_identity.identity_type 只写入这里定义的取值；登录页配置和登录记录也用这组取值，不另设登录方式枚举
 * <p>
 * EMAIL、PHONE 只在用户完成验证后写入；写入和查询前都用 {@link #normalize(String)} 统一格式，
 * 邮箱存小写，手机号存 E.164 格式；扫码平台的标识存平台返回的稳定账号标识，
 * 插件标识的大写形式对应不上常量的平台不接受绑定，也不按它查询身份
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Getter
@ContractEnum(dict = true)
public enum IdentityType {

    /**
     * 账号密码登录
     */
    ACCOUNT("ACCOUNT"),

    /**
     * 手机号登录
     */
    PHONE("PHONE"),

    /**
     * 邮箱登录
     */
    EMAIL("EMAIL"),

    /**
     * 企业微信扫码登录，标识为成员 userid
     */
    WECOM("WECOM"),

    /**
     * 飞书扫码登录，标识为 union_id
     */
    FEISHU("FEISHU"),

    /**
     * 钉钉扫码登录，标识为 unionId
     */
    DINGTALK("DINGTALK"),

    /**
     * 微信登录，网站和 App 共用 UnionID
     */
    WECHAT("WECHAT");

    /**
     * 登录标识的最大长度，与 sys_identity.identifier 列一致
     */
    private static final int IDENTIFIER_MAX_LENGTH = 128;

    /**
     * 创建或修改账号时允许 3 至 32 个 ASCII 字母、数字或下划线，与前端表单校验一致
     */
    private static final Pattern ACCOUNT_PATTERN = Pattern.compile("\\w{3,32}");

    /**
     * 扫码平台身份类型，按登录页图标顺序排列
     */
    private static final List<IdentityType> OAUTH_TYPES = List.of(WECOM, FEISHU, DINGTALK, WECHAT);

    /**
     * 账号身份类型的持久化编码
     */
    private final String code;

    /**
     * 初始化枚举值
     *
     * @param code 业务编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    IdentityType(String code) {
        this.code = code;
    }

    /**
     * 根据编码获取枚举实例
     *
     * @param code 身份类型编码
     * @return {@link IdentityType} 枚举实例；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public static IdentityType of(String code) {
        if (code == null) {
            return null;
        }
        return Arrays.stream(values()).filter(t -> Objects.equals(t.code, code)).findFirst().orElse(null);
    }

    /**
     * 是否为联系方式类身份，即需要验证码验证后才写入的邮箱和手机号
     *
     * @return {@code boolean} EMAIL、PHONE 返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public boolean isContact() {
        return this == EMAIL || this == PHONE;
    }

    /**
     * 是否为扫码平台身份，即扫码确认后绑定的第三方平台账号
     *
     * @return {@code boolean} WECOM、FEISHU、DINGTALK、WECHAT 返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public boolean isOAuth() {
        return OAUTH_TYPES.contains(this);
    }

    /**
     * 扫码平台对应的插件标识，即常量名的小写形式，也是前端回调地址中的平台段
     *
     * @return {@link String} 如 wecom；不是扫码平台时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public String oauthProvider() {
        return isOAuth() ? name().toLowerCase(Locale.ROOT) : null;
    }

    /**
     * 全部扫码平台身份类型，按登录页图标顺序排列
     *
     * @return {@link List} WECOM、FEISHU、DINGTALK、WECHAT
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public static List<IdentityType> oauthTypes() {
        return OAUTH_TYPES;
    }

    /**
     * 创建或修改账号时去除首尾空白，按 NFKC 规范化全角等兼容字符，再校验允许的字符和长度
     * <p>
     * 存量账号保留原标识，登录仍按账号精确匹配
     *
     * @param raw 用户提交的账号
     * @return {@link String} 规范化后的账号，输入为空白或结果不符合规则时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public static String normalizeAccount(String raw) {
        if (StringUtils.isBlank(raw)) {
            return null;
        }
        String normalized = Normalizer.normalize(raw.strip(), Normalizer.Form.NFKC);
        return ACCOUNT_PATTERN.matcher(normalized).matches() ? normalized : null;
    }

    /**
     * 按插件标识找到扫码平台身份类型
     *
     * @param provider 插件标识，如 wecom
     * @return {@link IdentityType} 扫码平台身份类型；对应不上或不是扫码平台时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public static IdentityType ofOAuthProvider(String provider) {
        if (StringUtils.isBlank(provider)) {
            return null;
        }
        String code = provider.toUpperCase(Locale.ROOT);
        return OAUTH_TYPES.stream()
            .filter(type -> type.code.equals(code))
            .findFirst()
            .orElse(null);
    }

    /**
     * 把用户输入的登录标识统一成存储格式；格式不合法时返回 null
     * <p>
     * 账号原样返回；邮箱去掉首尾空白后转小写；手机号去掉空白、短横线和括号，{@code 00} 开头视为加号，
     * 11 位中国大陆手机号补 {@code +86}，结果必须是 E.164 格式；扫码平台的账号标识只去掉首尾空白
     *
     * @param raw 用户输入的登录标识
     * @return {@link String} 存储格式的登录标识；为空或格式不合法时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public String normalize(String raw) {
        if (StringUtils.isBlank(raw)) {
            return null;
        }
        String normalized = switch (this) {
            case ACCOUNT -> raw;
            case EMAIL -> EmailUtils.normalize(raw);
            case PHONE -> PhoneUtils.normalize(raw);
            case WECOM, FEISHU, DINGTALK, WECHAT -> raw.strip();
        };
        return normalized == null || normalized.length() > IDENTIFIER_MAX_LENGTH ? null : normalized;
    }

}
