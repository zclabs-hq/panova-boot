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

package cn.zclabs.panova.common.util;

import cn.zclabs.panova.common.constants.Chars;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * 纯 JDK IP 字面量、CIDR 网段解析与公网地址判定工具
 * <p>
 * 供基础层与插件共用，不依赖 Servlet、Spring 或外部地理位置库，不主动发起 DNS 解析
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
public final class IpAddressUtils {

    /**
     * 点分十进制 IPv4 地址，每段 0 到 255 且不带前导零，避免 {@code 010} 这类写法被当成八进制
     */
    private static final Pattern IPV4_PATTERN = Pattern.compile(
        "^(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)(?:\\.(?:25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)){3}$");

    /**
     * 网段前缀长度，只接受 1 到 3 位数字，范围由地址类型决定
     */
    private static final Pattern PREFIX_PATTERN = Pattern.compile("^\\d{1,3}$");

    /**
     * IPv4 地址的字节数
     */
    private static final int IPV4_BYTES = 4;

    /**
     * IPv6 地址的字节数
     */
    private static final int IPV6_BYTES = 16;

    /**
     * IPv4 映射地址中全 1 标记的起始位置，之前的字节都为 0
     */
    private static final int MAPPED_MARKER_OFFSET = 10;

    /**
     * IPv4 映射地址 {@code ::ffff:0:0/96} 的固定前缀长度，后 4 字节是内嵌的 IPv4 地址
     */
    private static final int EMBEDDED_IPV4_OFFSET = 12;

    /**
     * 6to4 地址中内嵌 IPv4 的起始位置，紧跟在 {@code 2002::/16} 前缀之后
     */
    private static final int SIX_TO_FOUR_IPV4_OFFSET = 2;

    /**
     * 不属于公网的 IPv4 地址段：本网络、私有、运营商级 NAT、回环、链路本地、协议保留、文档示例、基准测试、组播、保留和广播
     */
    private static final List<IpRange> NON_PUBLIC_IPV4_RANGES = Stream.of(
            "0.0.0.0/8", "10.0.0.0/8", "100.64.0.0/10", "127.0.0.0/8", "169.254.0.0/16", "172.16.0.0/12",
            "192.0.0.0/24", "192.0.2.0/24", "192.168.0.0/16", "198.18.0.0/15", "198.51.100.0/24",
            "203.0.113.0/24", "224.0.0.0/4", "240.0.0.0/4")
        .map(IpAddressUtils::parseRange)
        .toList();

    /**
     * 不属于公网的 IPv6 地址段：唯一本地、链路本地、已废弃的站点本地、组播、文档示例、本地 NAT64 和 Teredo；
     * Teredo 内嵌的 IPv4 经过取反，不还原，整段拦截；未指定地址和回环地址的前 96 位为 0，按 IPv4 兼容地址处理
     */
    private static final List<IpRange> NON_PUBLIC_IPV6_RANGES = Stream.of(
            "fc00::/7", "fe80::/10", "fec0::/10", "ff00::/8", "2001:db8::/32", "64:ff9b:1::/48", "2001::/32")
        .map(IpAddressUtils::parseRange)
        .toList();

    /**
     * NAT64 知名前缀，后 4 字节是转换目标的 IPv4 地址
     */
    private static final IpRange NAT64_RANGE = parseRange("64:ff9b::/96");

    /**
     * 6to4 地址段，前缀后的 4 字节是隧道端点的 IPv4 地址
     */
    private static final IpRange SIX_TO_FOUR_RANGE = parseRange("2002::/16");

    private IpAddressUtils() {
    }

    /**
     * 判断文本是否为有效的单 IP 字面量或 CIDR 网段
     *
     * @param range 单个 IP 地址或 CIDR 网段，前后空白会被忽略
     * @return {@code boolean} 可解析为有效地址或网段时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static boolean isValidRange(String range) {
        return parseRange(range) != null;
    }

    /**
     * 将地址或网段规范为 {@code 网络地址/前缀长度}，用于范围比较
     * 单个地址补完整前缀，网段中的主机位归零
     *
     * @param range 单个 IP 地址或 CIDR 网段，前后空白会被忽略
     * @return {@link String} 统一写法；不是有效的地址或网段时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static String normalizeRange(String range) {
        IpRange parsed = parseRange(range);
        if (parsed == null) {
            return null;
        }
        try {
            String network = InetAddress.getByAddress(parsed.network()).getHostAddress();
            return String.join(Chars.SLASH, network, String.valueOf(parsed.prefix()));
        } catch (UnknownHostException ex) {
            return null;
        }
    }

    /**
     * 判断 IP 文本是否落在地址段内；IPv4 与 IPv6 互不匹配，IPv4 映射的 IPv6 地址按对应的 IPv4 地址处理
     *
     * @param ip    要判断的地址文本
     * @param range 单个 IP 地址或 CIDR 网段，前后空白会被忽略
     * @return {@code boolean} 地址落在地址段内时为 true；任一参数无法解析时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static boolean isInRange(String ip, String range) {
        IpRange parsed = parseRange(range);
        byte[] address = ip == null ? null : parseAddress(ip.strip());
        if (parsed == null || address == null) {
            return false;
        }
        return contains(parsed, address);
    }

    /**
     * 判断已解析的网络地址是否落在地址段内，地址族不同时不匹配
     *
     * @param address 已解析的网络地址，允许为 null
     * @param range   单个 IP 地址或 CIDR 网段，前后空白会被忽略
     * @return {@code boolean} 地址落在地址段内时为 true；地址为空或网段无法解析时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static boolean isInRange(InetAddress address, String range) {
        if (address == null) {
            return false;
        }
        IpRange parsed = parseRange(range);
        return parsed != null && contains(parsed, address.getAddress());
    }

    /**
     * 判断地址是否为可以对外连接的公网地址，用于发起外部请求前拦截内网和保留地址；
     * IPv4 映射、IPv4 兼容、NAT64 和 6to4 地址按内嵌的 IPv4 地址判断
     *
     * @param address 已解析的地址，允许为 null
     * @return {@code boolean} 公网地址时为 true；地址为 null 或属于非公网地址段时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static boolean isPublicAddress(InetAddress address) {
        if (address == null) {
            return false;
        }
        byte[] bytes = address.getAddress();
        byte[] ipv4 = bytes.length == IPV6_BYTES ? embeddedIpv4(bytes) : bytes;
        if (ipv4 != null) {
            return ipv4.length == IPV4_BYTES && NON_PUBLIC_IPV4_RANGES.stream().noneMatch(range -> contains(range, ipv4));
        }
        return NON_PUBLIC_IPV6_RANGES.stream().noneMatch(range -> contains(range, bytes));
    }

    /**
     * 取出 IPv6 地址内嵌的 IPv4 地址：前 80 位为 0 且随后 16 位为全 1 时是映射地址，前 96 位都为 0 时是兼容地址；
     * {@code ::} 和 {@code ::1} 按兼容地址取出后落在 {@code 0.0.0.0/8}，同样不是公网地址
     *
     * @param bytes 16 字节的 IPv6 地址
     * @return {@code byte[]} 内嵌的 4 字节 IPv4 地址；不是映射、兼容、NAT64 或 6to4 地址时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static byte[] embeddedIpv4(byte[] bytes) {
        // 1. 6to4 的 IPv4 紧跟前缀，NAT64 的在最后 4 字节，都按 IPv4 地址段判断
        if (contains(SIX_TO_FOUR_RANGE, bytes)) {
            return Arrays.copyOfRange(bytes, SIX_TO_FOUR_IPV4_OFFSET, SIX_TO_FOUR_IPV4_OFFSET + IPV4_BYTES);
        }
        if (contains(NAT64_RANGE, bytes)) {
            return Arrays.copyOfRange(bytes, EMBEDDED_IPV4_OFFSET, bytes.length);
        }

        // 2. 映射地址和兼容地址的前 80 位都为 0，随后 16 位区分两者
        if (IntStream.range(0, MAPPED_MARKER_OFFSET).anyMatch(i -> bytes[i] != 0)) {
            return null;
        }
        byte first = bytes[MAPPED_MARKER_OFFSET];
        byte second = bytes[MAPPED_MARKER_OFFSET + 1];
        boolean mapped = first == (byte) 0xff && second == (byte) 0xff;
        boolean compatible = first == 0 && second == 0;
        if (!mapped && !compatible) {
            return null;
        }
        return Arrays.copyOfRange(bytes, EMBEDDED_IPV4_OFFSET, bytes.length);
    }

    /**
     * 判断地址字节是否落在已解析的地址段内，地址族不同时不匹配
     *
     * @param range   已解析的地址段
     * @param address 地址字节
     * @return {@code boolean} 落在地址段内时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static boolean contains(IpRange range, byte[] address) {
        return address.length == range.network().length
            && Arrays.equals(mask(address, range.prefix()), range.network());
    }

    /**
     * 解析地址段，网络地址按前缀长度清零主机位
     *
     * @param range 单个 IP 地址或 CIDR 网段
     * @return {@link IpRange} 解析结果；格式不对或前缀超出地址位数时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static IpRange parseRange(String range) {
        if (range == null) {
            return null;
        }

        // 1. 拆出地址和可选的前缀长度
        String text = range.strip();
        int separator = text.indexOf(Chars.SLASH);
        byte[] address = parseAddress(separator < 0 ? text : text.substring(0, separator));
        if (address == null) {
            return null;
        }

        // 2. 没写前缀时按单个地址处理，写了前缀时不能超过地址位数
        int maxPrefix = address.length * Byte.SIZE;
        int prefix = maxPrefix;
        if (separator >= 0) {
            String prefixText = text.substring(separator + 1);
            if (!PREFIX_PATTERN.matcher(prefixText).matches()) {
                return null;
            }
            prefix = Integer.parseInt(prefixText);
            if (prefix > maxPrefix) {
                return null;
            }
        }
        return new IpRange(mask(address, prefix), prefix);
    }

    /**
     * 解析地址字面量；不含冒号的按 IPv4 严格校验，其余交给 JDK 按 IPv6 解析
     *
     * @param text 地址文本
     * @return {@code byte[]} 地址字节，IPv4 为 4 字节，IPv6 为 16 字节；无法解析时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static byte[] parseAddress(String text) {
        if (text.isEmpty() || (!text.contains(Chars.COLON) && !IPV4_PATTERN.matcher(text).matches())) {
            return null;
        }
        try {
            return InetAddress.ofLiteral(text).getAddress();
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /**
     * 保留地址的前若干位，其余位清零
     *
     * @param address 地址字节
     * @param prefix  保留的位数
     * @return {@code byte[]} 清零主机位后的新数组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static byte[] mask(byte[] address, int prefix) {
        byte[] network = address.clone();
        for (int i = 0; i < network.length; i++) {
            // -1 的各位全为 1，左移后低位补 0，转成 byte 后正好保留前 keptBits 位
            int keptBits = Math.clamp(prefix - (long) i * Byte.SIZE, 0, Byte.SIZE);
            network[i] &= (byte) (-1 << (Byte.SIZE - keptBits));
        }
        return network;
    }

    /**
     * 解析后的地址段
     *
     * @param network 清零主机位后的网络地址
     * @param prefix  前缀长度
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private record IpRange(byte[] network, int prefix) {
    }
}
