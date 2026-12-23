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

package cn.zclabs.panova.modules.system.controller.vo.setting;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * IP 黑名单结果
 *
 * @param rules 黑名单规则
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
@Schema(title = "IP 黑名单结果", description = "接口返回的 IP 黑名单，名单内的 IP 不能登录。")
public record SysIpBlockSettingVO(
    List<Rule> rules) implements Serializable {

    @Serial
    private static final long serialVersionUID = 4967834681851863254L;

    /**
     * IP 黑名单规则结果
     *
     * @param address 单个 IP 地址或 CIDR 网段
     * @param remark  备注
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    @Schema(name = "SysIpBlockSettingVO.Rule", title = "IP 黑名单规则结果", description = "接口返回的一条 IP 黑名单规则。")
    public record Rule(
        String address,
        String remark) implements Serializable {

        @Serial
        private static final long serialVersionUID = -3774703007451234823L;

    }
}
