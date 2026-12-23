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

package cn.zclabs.panova.plugins.message.channel.api.support;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.plugins.message.channel.api.MessageSender;
import org.apache.commons.lang3.StringUtils;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 即时通讯群机器人 Webhook 地址安全校验与日志脱敏工具
 * <p>
 * 强制要求 HTTPS 协议、精确匹配平台官方域名，拒绝用户信息、自定义端口、编码穿越及非白名单路径
 * 本校验仅覆盖协议、域名与路径白名单，不做 DNS 解析校验，需配合外网边界策略使用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public final class ImWebhookValidator {

    /**
     * 仅允许 HTTPS 协议
     */
    private static final String HTTPS_SCHEME = "https";

    /**
     * HTTPS 标准端口
     */
    private static final int HTTPS_PORT = 443;

    /**
     * 匹配查询参数中的常见敏感键值，防止异常或日志泄露密钥
     */
    private static final Pattern SENSITIVE_QUERY_PARAM = Pattern.compile(
        "(?i)([?&](?:key|access_token|secret|sign|corpsecret|appsecret|token)=)([^&\\s]+)");

    /**
     * 匹配飞书 Webhook 路径末尾的令牌段
     */
    private static final Pattern FEISHU_HOOK_PATH = Pattern.compile("(?i)(/open-apis/bot/v2/hook/)([^/?#\\s]+)");

    private ImWebhookValidator() {
    }

    /**
     * 校验 Webhook 地址是否属于指定平台的官方域名和精确路径
     *
     * @param rawUrl       原始地址
     * @param allowedHost  允许的官方主机名，如 {@code qyapi.weixin.qq.com}
     * @param requiredPath 必须精确匹配的路径，如 {@code /cgi-bin/webhook/send}
     * @return {@link URI} 校验通过后的安全 URI
     * @throws BizException 地址格式非法或不在白名单内时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static URI validateOfficialWebhook(String rawUrl, String allowedHost, String requiredPath) {
        URI uri = validateOfficialWebhookUri(rawUrl, allowedHost);
        String rawPath = uri.getRawPath();
        if (StringUtils.isBlank(requiredPath) || !requiredPath.equals(rawPath)) {
            throw BizException.i18n("message.channel.im.webhook-blocked");
        }
        return uri;
    }

    /**
     * 校验 Webhook 地址是否属于指定平台的官方域名且路径满足正则约束
     *
     * @param rawUrl      原始地址
     * @param allowedHost 允许的官方主机名，如 {@code open.feishu.cn}
     * @param pathPattern 必须匹配的路径正则表达式
     * @return {@link URI} 校验通过后的安全 URI
     * @throws BizException 地址格式非法或不在白名单内时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static URI validateOfficialWebhook(String rawUrl, String allowedHost, Pattern pathPattern) {
        URI uri = validateOfficialWebhookUri(rawUrl, allowedHost);
        String rawPath = uri.getRawPath();
        if (pathPattern == null || !pathPattern.matcher(rawPath).matches()) {
            throw BizException.i18n("message.channel.im.webhook-blocked");
        }
        return uri;
    }

    /**
     * 校验 Webhook 协议、主机名及路径安全性，确保仅放行安全路径文本
     *
     * @param rawUrl      原始地址
     * @param allowedHost 允许的官方主机名
     * @return {@link URI} 基础安全校验通过的 URI
     * @throws BizException 地址格式非法或存在安全风险时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static URI validateOfficialWebhookUri(String rawUrl, String allowedHost) {
        if (StringUtils.isBlank(rawUrl)) {
            throw BizException.i18n("message.channel.im.webhook-blocked");
        }
        String trimmed = rawUrl.strip();
        if (containsControlOrSpace(trimmed)) {
            throw BizException.i18n("message.channel.im.webhook-blocked");
        }

        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException ex) {
            throw BizException.i18n("message.channel.im.webhook-blocked");
        }

        // 1. 仅允许 HTTPS，禁止携带用户信息、片段标识或非 443 端口
        if (!HTTPS_SCHEME.equalsIgnoreCase(uri.getScheme())
            || uri.getRawUserInfo() != null
            || uri.getRawFragment() != null
            || (uri.getPort() != -1 && uri.getPort() != HTTPS_PORT)) {
            throw BizException.i18n("message.channel.im.webhook-blocked");
        }

        // 2. 精确匹配官方域名，拒绝 IP、子域伪造以及含 @ 的主机认证信息绕过
        String host = uri.getHost();
        String rawAuthority = uri.getRawAuthority();
        if (StringUtils.isBlank(host)
            || StringUtils.isBlank(rawAuthority)
            || rawAuthority.contains(Chars.AT)
            || !allowedHost.equalsIgnoreCase(host)) {
            throw BizException.i18n("message.channel.im.webhook-blocked");
        }
        String expectedAuthority = uri.getPort() == HTTPS_PORT
            ? allowedHost.toLowerCase(Locale.ROOT) + Chars.COLON + HTTPS_PORT
            : allowedHost.toLowerCase(Locale.ROOT);
        if (!expectedAuthority.equals(rawAuthority.toLowerCase(Locale.ROOT))) {
            throw BizException.i18n("message.channel.im.webhook-blocked");
        }

        // 3. 拒绝含百分比编码、双斜杠、路径穿越或反斜杠的路径
        String rawPath = uri.getRawPath();
        if (StringUtils.isBlank(rawPath)
            || rawPath.contains(Chars.PERCENT)
            || rawPath.contains("//")
            || rawPath.contains("..")
            || rawPath.contains(Chars.BACKSLASH)) {
            throw BizException.i18n("message.channel.im.webhook-blocked");
        }
        return uri;
    }

    /**
     * 对 Webhook 地址脱敏，仅保留协议、主机名和隐藏密钥后的路径，不包含查询参数
     *
     * @param uri 校验后的 URI
     * @return {@link String} 脱敏地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static String redact(URI uri) {
        if (uri == null) {
            return Chars.EMPTY;
        }
        String path = StringUtils.defaultString(uri.getRawPath());
        String maskedPath = FEISHU_HOOK_PATH.matcher(path).replaceAll("$1" + Chars.MASK);
        return "%s://%s%s".formatted(uri.getScheme(), uri.getHost(), maskedPath);
    }

    /**
     * 清理错误原因中的密钥、令牌和 Webhook 参数，并截断至允许的最大长度
     *
     * @param raw     原始错误描述
     * @param secrets 需要遮蔽的敏感文本
     * @return {@link String} 脱敏且截断后的单行原因
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static String sanitizeReason(String raw, String... secrets) {
        if (StringUtils.isBlank(raw)) {
            return Chars.EMPTY;
        }
        String sanitized = raw;
        if (secrets != null) {
            sanitized = Arrays.stream(secrets)
                .filter(StringUtils::isNotBlank)
                .reduce(sanitized, (text, secret) -> text.replace(secret, Chars.FOUR_CHAR_MASK));
        }
        sanitized = SENSITIVE_QUERY_PARAM.matcher(sanitized).replaceAll("$1" + Chars.FOUR_CHAR_MASK);
        sanitized = FEISHU_HOOK_PATH.matcher(sanitized).replaceAll("$1" + Chars.FOUR_CHAR_MASK);
        return StringUtils.abbreviate(sanitized.replaceAll("\\s+", Chars.SPACE).trim(), MessageSender.REASON_MAX);
    }

    /**
     * 检查字符串是否包含空白或 ASCII 控制字符
     *
     * @param value 文本
     * @return {@code boolean} 存在空白或控制字符返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static boolean containsControlOrSpace(String value) {
        return value.chars().anyMatch(ch -> Character.isWhitespace(ch) || Character.isISOControl(ch));
    }
}
