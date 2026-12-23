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

import cn.zclabs.panova.modules.system.api.enums.IpAllowScope;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * IP 白名单，对应 {@code security.ip_allow_policy} 设置组；开启后仅放行命中规则的客户端 IP
 * <p>
 * 平台配置仅保护平台后台，租户配置仅保护各自租户工作区，互不继承也不互相覆盖；
 * 客户端 IP 取容器确认的来源地址，部署在反向代理后面时须先配置容器信任代理转发头
 *
 * @param enabled 是否开启 IP 白名单
 * @param scope   白名单生效范围，仅登录入口或全部请求
 * @param rules   允许访问的单个 IP 或 CIDR 网段列表，上限 {@value #MAX_RULES} 条
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
public record IpAllowSetting(
    boolean enabled,
    @NotNull(message = "{system.setting.ip-allow.validation.scope.required}") IpAllowScope scope,
    @NotNull(message = "{system.setting.ip-allow.validation.rules.required}")
    @Size(max = MAX_RULES, message = "{system.setting.ip-allow.validation.rules.size}")
    List<IpBlockSetting.@NotNull(message = "{system.setting.ip-allow.validation.rule.required}") @Valid Rule> rules) {

    /**
     * 设置组标识
     */
    public static final String SETTING_KEY = "security.ip_allow_policy";

    /**
     * 规则条数上限，沿用 IP 黑名单的匹配条数上限
     */
    public static final int MAX_RULES = IpBlockSetting.MAX_RULES;

    /**
     * 补齐缺省范围与不可变规则列表
     *
     * @param enabled 是否开启 IP 白名单
     * @param scope   白名单生效范围
     * @param rules   允许访问的地址规则
     */
    public IpAllowSetting {
        scope = Objects.requireNonNullElse(scope, IpAllowScope.LOGIN_ONLY);
        if (rules == null) {
            rules = List.of();
        } else if (rules.stream().anyMatch(Objects::isNull)) {
            rules = Collections.unmodifiableList(new ArrayList<>(rules));
        } else {
            rules = List.copyOf(rules);
        }
    }

    /**
     * 默认关闭白名单，不限制来源 IP
     *
     * @return {@link IpAllowSetting} 默认关闭的白名单策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static IpAllowSetting defaultSetting() {
        return new IpAllowSetting(false, IpAllowScope.LOGIN_ONLY, List.of());
    }

    /**
     * 查找覆盖指定客户端 IP 的第一条规则
     *
     * @param ip 客户端 IP
     * @return {@link IpBlockSetting.Rule} 命中的规则；不在名单内或 IP 无法解析时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public IpBlockSetting.Rule findRule(String ip) {
        return IpBlockSetting.Rule.firstMatch(rules, ip);
    }

    /**
     * 判断指定客户端 IP 是否允许访问；未开启白名单时始终放行
     *
     * @param ip 客户端 IP
     * @return {@code boolean} 未开启或命中任一白名单规则时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public boolean isAllowed(String ip) {
        return !enabled || findRule(ip) != null;
    }

    /**
     * 判断是否需要拦截工作区内的全部已登录业务请求
     *
     * @return {@code boolean} 开启白名单且生效范围为全部请求时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public boolean appliesToAllRequests() {
        return enabled && scope == IpAllowScope.ALL_REQUESTS;
    }
}
