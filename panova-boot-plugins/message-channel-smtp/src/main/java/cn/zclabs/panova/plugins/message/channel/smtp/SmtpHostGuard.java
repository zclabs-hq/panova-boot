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
import cn.zclabs.panova.common.util.IpAddressUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * SMTP 服务器地址校验，默认拒绝回环、私网、链路本地、组播等保留网段，也包括云服务元数据地址
 * 部署配置可放行指定主机名、IP 或 CIDR 网段
 * <p>
 * 保存时校验服务器地址，连接测试和投递时均在建立连接前检查当前解析结果
 * 公网地址与 CIDR 网段匹配复用 {@link IpAddressUtils}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@Slf4j
final class SmtpHostGuard {

    /**
     * 放行清单，元素为主机名、单个 IP 或 CIDR 网段
     */
    private final List<String> allowedHosts;

    /**
     * SMTP 主机和放行清单的解析入口，测试可提供固定解析结果
     */
    private final Lookup lookup;

    /**
     * 使用 JDK 的地址解析创建 SMTP 校验器
     *
     * @param allowedHosts 部署配置中的放行清单，可为空
     */
    SmtpHostGuard(List<String> allowedHosts) {
        this(allowedHosts, InetAddress::getAllByName);
    }

    /**
     * 使用指定的解析入口创建 SMTP 地址校验器
     *
     * @param allowedHosts 部署配置中的放行清单，可为空
     * @param lookup       地址解析入口
     */
    SmtpHostGuard(List<String> allowedHosts, Lookup lookup) {
        this.allowedHosts = Objects.requireNonNullElse(allowedHosts, List.<String>of()).stream()
            .map(StringUtils::trimToNull).filter(Objects::nonNull).toList();
        this.lookup = lookup;
    }

    /**
     * 校验 SMTP 服务器地址，先按放行清单匹配地址文本，需要解析时检查解析结果
     * 解析失败按配置错误处理
     *
     * @param host SMTP 服务器地址
     * @throws BizException 主机无法解析，或解析结果均被拒绝时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    void checkHost(String host) {
        if (allowedByName(host)) {
            return;
        }

        InetAddress[] addresses;
        try {
            addresses = lookup.find(host);
        } catch (UnknownHostException ex) {
            log.warn("SMTP 主机无法解析, host={}", host);
            throw BizException.i18n("message.channel.smtp.host-unresolvable");
        }
        checkAddresses(host, addresses);
    }

    /**
     * 根据当前解析结果检查 SMTP 服务器地址，至少有一个地址通过校验时才允许连接
     *
     * @param host      主机名，用于日志
     * @param addresses 解析结果
     * @throws BizException 解析结果为空或没有地址通过校验时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    void checkAddresses(String host, InetAddress[] addresses) {
        if (addresses != null && Arrays.stream(addresses).anyMatch(this::connectable)) {
            return;
        }
        log.warn("SMTP 主机解析结果均被拒绝, host={}", host);
        throw BizException.i18n("message.channel.smtp.host-blocked");
    }

    /**
     * 检查地址是否通过校验，命中默认拒绝网段时还需匹配放行清单
     *
     * @param address 解析出的地址
     * @return {@code boolean} 通过地址校验时为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    private boolean connectable(InetAddress address) {
        if (IpAddressUtils.isPublicAddress(address)) {
            return true;
        }
        return allowedHosts.stream().anyMatch(entry -> matchesAllowEntry(entry, address));
    }

    /**
     * 判断地址是否命中单条放行项，放行项为 CIDR 或 IP 字面量时直接按网段匹配，为主机名时解析后按地址比较
     *
     * @param entry   放行清单中的一项
     * @param address 已解析的地址
     * @return {@code boolean} 命中该放行项时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    private boolean matchesAllowEntry(String entry, InetAddress address) {
        if (IpAddressUtils.isValidRange(entry)) {
            return IpAddressUtils.isInRange(address, entry);
        }
        try {
            InetAddress[] allowed = lookup.find(entry);
            return allowed != null && Arrays.asList(allowed).contains(address);
        } catch (UnknownHostException ex) {
            log.warn("SMTP 放行项无法解析, entry={}", entry);
            return false;
        }
    }

    /**
     * 检查服务器地址文本是否与放行清单中的一项相同，比较时忽略大小写
     *
     * @param host SMTP 服务器地址
     * @return {@code boolean} 放行时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    private boolean allowedByName(String host) {
        return allowedHosts.stream().anyMatch(entry -> entry.equalsIgnoreCase(host));
    }

    /**
     * 域名解析
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    interface Lookup {

        /**
         * 解析主机的全部地址
         *
         * @param host 主机名或地址字面量
         * @return {@code InetAddress[]} 全部解析结果
         * @throws UnknownHostException 无法解析时
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-04
         */
        InetAddress[] find(String host) throws UnknownHostException;
    }
}
