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

package cn.zclabs.panova.modules.system.domain.setting;

import cn.zclabs.panova.infrastructure.web.IpUtils;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.apache.commons.lang3.StringUtils;

import java.util.List;

/**
 * IP 黑名单，对应 {@code security.ip_block_policy} 设置组；名单内的 IP 不能登录、发送登录验证码和获取图形验证
 * <p>
 * 只拦截登录入口，已登录的会话不受影响，需要时到在线会话中强制下线；客户端 IP 取容器确认的来源地址，部署在反向代理后面时要先让容器信任代理的转发头
 *
 * @param rules 黑名单规则，按单个地址或网段匹配；为空表示不限制
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
public record IpBlockSetting(
    @NotNull @Size(max = MAX_RULES) List<@NotNull @Valid Rule> rules) {

    /**
     * 设置组标识
     */
    public static final String SETTING_KEY = "security.ip_block_policy";

    /**
     * 规则条数上限，登录请求逐条匹配，条数过多时应改为在网关或防火墙拦截
     */
    public static final int MAX_RULES = 200;

    /**
     * 默认不拉黑任何 IP
     *
     * @return {@link IpBlockSetting} 空黑名单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    public static IpBlockSetting defaultSetting() {
        return new IpBlockSetting(List.of());
    }

    /**
     * 查找覆盖该 IP 的第一条规则
     *
     * @param ip 客户端 IP
     * @return {@link Rule} 命中的规则；不在名单内或 IP 无法解析时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    public Rule findRule(String ip) {
        return Rule.firstMatch(rules, ip);
    }

    /**
     * IP 黑名单中的一条规则
     *
     * @param address 单个 IPv4、IPv6 地址或 CIDR 网段，如 {@code 203.0.113.7}、{@code 203.0.113.0/24}
     * @param remark  备注，记录拉黑原因，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    public record Rule(
        @NotBlank @Size(max = 64) String address,
        @Size(max = 100) String remark) {

        /**
         * 按配置顺序查找覆盖客户端地址的第一条规则，允许和封禁列表都按此顺序匹配
         *
         * @param rules 已校验的地址规则
         * @param ip    客户端 IP
         * @return {@link Rule} 首条匹配规则，没有匹配时为空
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-05
         */
        static Rule firstMatch(List<Rule> rules, String ip) {
            return rules.stream().filter(rule -> IpUtils.isInRange(ip, rule.address())).findFirst().orElse(null);
        }

        /**
         * 备注去掉首尾空白，只有空白时按没有备注处理；前端输入时保留空格，统一在这里整理
         *
         * @param address 单个地址或网段
         * @param remark  备注
         */
        public Rule {
            remark = StringUtils.trimToNull(remark);
        }
    }
}
