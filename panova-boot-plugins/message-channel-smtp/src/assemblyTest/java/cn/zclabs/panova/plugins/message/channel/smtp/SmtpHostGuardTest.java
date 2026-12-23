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

package cn.zclabs.panova.plugins.message.channel.smtp;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * SMTP 服务器默认只允许公网地址，可按主机名、IP 或 CIDR 网段配置放行项
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-05
 */
class SmtpHostGuardTest {

    @BeforeEach
    void setUp() {
        StaticMessageSource source = new StaticMessageSource();
        source.setUseCodeAsDefaultMessage(true);
        new I18nUtils(source);
    }

    @Test
    void loopbackAndPrivateAddressesAreRejected() {
        SmtpHostGuard guard = new SmtpHostGuard(List.of());
        for (String host : new String[]{"127.0.0.1", "localhost", "169.254.169.254", "100.100.100.200",
            "10.1.2.3", "172.16.0.1", "192.168.1.1", "0.0.0.0", "224.0.0.1", "::1", "fe80::1", "fc00::1"}) {
            BizException ex = assertThrows(BizException.class, () -> guard.checkHost(host), host);
            assertEquals("message.channel.smtp.host-blocked", ex.getMessageKey());
        }
    }

    @Test
    void publicLiteralPasses() {
        SmtpHostGuard guard = new SmtpHostGuard(List.of());
        assertDoesNotThrow(() -> guard.checkHost("8.8.8.8"));
        assertDoesNotThrow(() -> guard.checkHost("203.0.114.1"));
    }

    @Test
    void unresolvableHostIsReported() {
        SmtpHostGuard guard = new SmtpHostGuard(List.of(), host -> {
            throw new UnknownHostException(host);
        });

        BizException ex = assertThrows(BizException.class, () -> guard.checkHost("no-such-host.invalid"));

        assertEquals("message.channel.smtp.host-unresolvable", ex.getMessageKey());
    }

    @Test
    void allowlistedHostNameAndAddressPass() {
        SmtpHostGuard byName = new SmtpHostGuard(List.of("mail.internal.example.com"));
        assertDoesNotThrow(() -> byName.checkHost("MAIL.INTERNAL.EXAMPLE.COM"));

        SmtpHostGuard byAddress = new SmtpHostGuard(List.of("10.9.8.7"));
        assertDoesNotThrow(() -> byAddress.checkHost("10.9.8.7"));

        SmtpHostGuard byCidr = new SmtpHostGuard(List.of("192.168.0.0/16"));
        assertDoesNotThrow(() -> byCidr.checkHost("192.168.20.30"));
    }

    @Test
    void dnsRebindingIsCaughtAtConnectTime() {
        // 保存时通过地址校验，连接时若只解析到非公网地址，复查应拒绝
        SmtpHostGuard guard = new SmtpHostGuard(List.of(), host -> "mail.example.com".equals(host)
            ? new InetAddress[]{InetAddress.ofLiteral("10.1.2.3")}
            : InetAddress.getAllByName(host));

        BizException ex = assertThrows(BizException.class, () -> guard.checkHost("mail.example.com"));

        assertEquals("message.channel.smtp.host-blocked", ex.getMessageKey());
    }

    @Test
    void onePublicAddressIsEnoughAmongFoundAddresses() {
        SmtpHostGuard guard = new SmtpHostGuard(List.of(),
            host -> new InetAddress[]{InetAddress.ofLiteral("10.1.2.3"), InetAddress.ofLiteral("8.8.8.8")});

        assertDoesNotThrow(() -> guard.checkHost("mixed.example.com"));
    }

    @Test
    void mappedIpv4AddressesFollowTheIpv4Ranges() {
        SmtpHostGuard guard = new SmtpHostGuard(List.of());
        BizException ex = assertThrows(BizException.class, () -> guard.checkHost("::ffff:10.1.2.3"));
        assertEquals("message.channel.smtp.host-blocked", ex.getMessageKey());
        assertDoesNotThrow(() -> guard.checkHost("::ffff:8.8.8.8"));
    }

    /**
     * NAT64、6to4 与 IPv4 兼容等内嵌 IPv4 地址同样按内网段拦截，避免通过转换前缀绕过校验
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Test
    void nat64SixToFourAndCompatibleInternalIpv4AreRejected() {
        SmtpHostGuard guard = new SmtpHostGuard(List.of());
        for (String host : new String[]{"64:ff9b::10.1.2.3", "2002:0a01:0203::1", "::10.1.2.3"}) {
            BizException ex = assertThrows(BizException.class, () -> guard.checkHost(host), host);
            assertEquals("message.channel.smtp.host-blocked", ex.getMessageKey());
        }
    }
}
