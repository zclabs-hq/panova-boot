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

package cn.zclabs.panova.infrastructure.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.InetAddress;
import java.net.UnknownHostException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * IP 地址段的解析与匹配：单个地址、IPv4 和 IPv6 网段、IPv4 映射地址、无法解析的写法，以及公网地址判断
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class IpUtilsTest {

    @Test
    void singleAddressMatchesOnlyItself() {
        assertThat(IpUtils.isInRange("203.0.113.7", "203.0.113.7")).isTrue();
        assertThat(IpUtils.isInRange("203.0.113.8", "203.0.113.7")).isFalse();
        assertThat(IpUtils.isInRange("203.0.113.7", " 203.0.113.7 ")).isTrue();
    }

    @Test
    void cidrRangeMatchesAddressesInsideIt() {
        assertThat(IpUtils.isInRange("203.0.113.200", "203.0.113.0/24")).isTrue();
        assertThat(IpUtils.isInRange("203.0.114.1", "203.0.113.0/24")).isFalse();
        assertThat(IpUtils.isInRange("10.20.30.40", "10.0.0.0/8")).isTrue();
        assertThat(IpUtils.isInRange("172.31.255.255", "172.16.0.0/12")).isTrue();
        assertThat(IpUtils.isInRange("172.32.0.0", "172.16.0.0/12")).isFalse();
        assertThat(IpUtils.isInRange("2001:db8:abcd::1", "2001:db8::/32")).isTrue();
        assertThat(IpUtils.isInRange("2001:db9::1", "2001:db8::/32")).isFalse();
    }

    @Test
    void ipv4MappedAddressMatchesIpv4RangeButFamiliesDoNotMix() {
        assertThat(IpUtils.isInRange("::ffff:203.0.113.7", "203.0.113.0/24")).isTrue();
        assertThat(IpUtils.isInRange("::1", "0.0.0.0/0")).isFalse();
        assertThat(IpUtils.isInRange("127.0.0.1", "::/0")).isFalse();
    }

    @Test
    void unparsableInputNeverMatches() {
        assertThat(IpUtils.isInRange("unknown", "0.0.0.0/0")).isFalse();
        assertThat(IpUtils.isInRange(null, "0.0.0.0/0")).isFalse();
        assertThat(IpUtils.isInRange("203.0.113.7", "203.0.113.0/33")).isFalse();
        assertThat(IpUtils.isInRange("203.0.113.7", "example.com")).isFalse();
    }

    @Test
    void normalizeRangeTreatsEquivalentWritingsAsTheSameRange() {
        assertThat(IpUtils.normalizeRange("192.168.1.5/24")).isEqualTo(IpUtils.normalizeRange("192.168.1.0/24"));
        assertThat(IpUtils.normalizeRange("203.0.113.7")).isEqualTo(IpUtils.normalizeRange("203.0.113.7/32"));
        assertThat(IpUtils.normalizeRange("2001:DB8::1")).isEqualTo(IpUtils.normalizeRange("2001:db8:0:0:0:0:0:1"));
    }

    @Test
    void normalizeRangeRejectsInvalidWritings() {
        assertThat(IpUtils.normalizeRange("256.1.1.1")).isNull();
        assertThat(IpUtils.normalizeRange("010.1.1.1")).isNull();
        assertThat(IpUtils.normalizeRange("1.2.3")).isNull();
        assertThat(IpUtils.normalizeRange("1.2.3.4/")).isNull();
        assertThat(IpUtils.normalizeRange("1.2.3.4/-1")).isNull();
        assertThat(IpUtils.normalizeRange("2001:db8::/129")).isNull();
        assertThat(IpUtils.normalizeRange("localhost")).isNull();
        assertThat(IpUtils.normalizeRange("")).isNull();
        assertThat(IpUtils.normalizeRange(null)).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"8.8.8.8", "1.1.1.1", "100.128.0.1", "172.32.0.1", "198.20.0.1", "223.255.255.254",
        "2606:4700:4700::1111", "2001:4860:4860::8888", "::ffff:8.8.8.8", "::8.8.8.8", "64:ff9b::8.8.8.8",
        "2002:808:808::1"})
    void publicAddressIsAllowed(String ip) {
        assertThat(IpUtils.isPublicAddress(InetAddress.ofLiteral(ip))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.0.0.0", "0.1.2.3", "10.1.2.3", "100.64.0.1", "100.127.255.255", "127.0.0.1",
        "169.254.169.254", "172.16.0.1", "172.31.255.255", "192.0.0.8", "192.0.2.1", "192.168.1.1", "198.18.0.1",
        "198.19.255.255", "198.51.100.7", "203.0.113.7", "224.0.0.1", "239.255.255.250", "240.0.0.1",
        "255.255.255.255"})
    void nonPublicIpv4IsRejected(String ip) {
        assertThat(IpUtils.isPublicAddress(InetAddress.ofLiteral(ip))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"::", "::1", "fc00::1", "fd12:3456::1", "fe80::1", "febf::1", "fec0::1", "ff02::1",
        "2001:db8::1", "::ffff:127.0.0.1", "::ffff:10.0.0.1", "::ffff:169.254.169.254", "::127.0.0.1",
        "::192.168.0.1"})
    void nonPublicIpv6AndEmbeddedIpv4AreRejected(String ip) {
        assertThat(IpUtils.isPublicAddress(InetAddress.ofLiteral(ip))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"64:ff9b::127.0.0.1", "64:ff9b::a9fe:a9fe", "64:ff9b::10.0.0.1", "2002:7f00:1::1",
        "2002:c0a8:101::1", "2002:a9fe:a9fe::", "64:ff9b:1::8.8.8.8", "2001::1"})
    void nat64SixToFourAndTeredoCannotReachInternalIpv4(String ip) {
        assertThat(IpUtils.isPublicAddress(InetAddress.ofLiteral(ip))).isFalse();
    }

    @Test
    void embeddedIpv4InSixteenByteFormIsChecked() throws UnknownHostException {
        byte[] mapped = new byte[16];
        mapped[10] = (byte) 0xff;
        mapped[11] = (byte) 0xff;
        mapped[12] = 10;
        mapped[15] = 1;
        assertThat(IpUtils.isPublicAddress(InetAddress.getByAddress("mapped.test", mapped))).isFalse();
        assertThat(IpUtils.isPublicAddress(null)).isFalse();
    }
}
