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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.util.IpAddressUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpHeaders;

import java.net.InetAddress;

/**
 * 读取来源 IP、User-Agent 并整理格式，支持 IP 和 CIDR 范围判断
 * 来源地址取 Servlet 容器，不解析代理头或执行 DNS 查询
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class IpUtils {

    /**
     * 登录与代入会话 User-Agent 的截断上限，按 String.length 计数
     */
    private static final int USER_AGENT_MAX_LENGTH = 512;

    /**
     * 从当前 Servlet 请求读取来源地址
     *
     * @return {@link String} 客户端 IP 地址；没有请求上下文或容器未提供地址时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static String getClientIp() {
        return getClientIp(HttpRequestUtils.currentRequest());
    }

    /**
     * 读取容器确认的客户端地址；反向代理必须由容器统一处理转发头，业务代码不信任客户端直接提交的头部
     *
     * @param request HTTP 请求，允许为 null
     * @return {@link String} 客户端 IP 地址；请求为 null 或容器未提供地址时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static String getClientIp(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        return normalize(request.getRemoteAddr());
    }

    /**
     * 整理 IP 的方括号、端口和 IPv6 区域标识，不校验地址合法性
     *
     * @param ip 原始 IP 字符串，允许为空白
     * @return {@link String} 去除方括号、端口和区域标识后的 IP；输入为空白时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    private static String normalize(String ip) {
        // 1. 空白视为取不到地址，其余先去除首尾空白
        if (StringUtils.isBlank(ip)) {
            return null;
        }
        String result = ip.trim();

        // 2. 方括号内保留 IPv6 地址，只有一个冒号时按 IPv4 地址后的端口处理
        if (result.charAt(0) == '[') {
            int end = result.indexOf(']');
            if (end > 0) {
                result = result.substring(1, end);
            }
        } else {
            int firstColon = result.indexOf(Chars.COLON);
            if (firstColon > 0 && firstColon == result.lastIndexOf(Chars.COLON)) {
                result = result.substring(0, firstColon);
            }
        }

        // 3. 去掉 IPv6 区域标识
        int zoneIdx = result.indexOf(Chars.PERCENT);
        if (zoneIdx > 0) {
            result = result.substring(0, zoneIdx);
        }
        return result;
    }

    /**
     * 从当前请求上下文获取 User-Agent 头
     *
     * @return {@link String} User-Agent 字符串；没有请求上下文或请求头为空白时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static String getUserAgent() {
        HttpServletRequest request = HttpRequestUtils.currentRequest();
        if (request == null) {
            return null;
        }
        String ua = request.getHeader(HttpHeaders.USER_AGENT);
        return StringUtils.defaultIfBlank(ua, null);
    }

    /**
     * 按 UTF-16 代码单元将 User-Agent 截断到配置长度，供登录和代入会话保存
     *
     * @param userAgent 原始 UA，允许为 null
     * @return {@link String} 截断后的 UA；输入为 null 时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static String truncateUserAgent(String userAgent) {
        if (userAgent == null) {
            return null;
        }
        return userAgent.length() <= USER_AGENT_MAX_LENGTH
            ? userAgent
            : userAgent.substring(0, USER_AGENT_MAX_LENGTH);
    }

    /**
     * 将地址或网段规范为 {@code 网络地址/前缀长度}，用于范围比较
     * 单个地址补完整前缀，网段中的主机位归零
     *
     * @param range 单个 IP 地址或 CIDR 网段，前后空白会被忽略
     * @return {@link String} 统一写法；不是有效的地址或网段时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static String normalizeRange(String range) {
        return IpAddressUtils.normalizeRange(range);
    }

    /**
     * 判断 IP 是否落在地址段内；IPv4 与 IPv6 互不匹配，IPv4 映射的 IPv6 地址按对应的 IPv4 地址处理
     *
     * @param ip    要判断的地址
     * @param range 单个 IP 地址或 CIDR 网段，前后空白会被忽略
     * @return {@code boolean} 地址落在地址段内时为 true；任一参数无法解析时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static boolean isInRange(String ip, String range) {
        return IpAddressUtils.isInRange(ip, range);
    }

    /**
     * 判断地址是否为可以对外连接的公网地址，用于发起外部请求前拦截内网和保留地址；
     * IPv4 映射、IPv4 兼容、NAT64 和 6to4 地址按内嵌的 IPv4 地址判断
     *
     * @param address 已解析的地址，允许为 null
     * @return {@code boolean} 公网地址时为 true；地址为 null 或属于非公网地址段时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static boolean isPublicAddress(InetAddress address) {
        return IpAddressUtils.isPublicAddress(address);
    }
}
