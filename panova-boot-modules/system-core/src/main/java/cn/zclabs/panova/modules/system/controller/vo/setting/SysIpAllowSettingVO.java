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

import cn.zclabs.panova.modules.system.api.enums.IpAllowScope;
import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * IP 白名单结果
 *
 * @param enabled 是否开启 IP 白名单
 * @param scope   白名单生效范围
 * @param rules   白名单规则列表
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Schema(title = "IP 白名单结果", description = "接口返回的 IP 白名单，开启后仅放行命中规则的来源 IP。")
public record SysIpAllowSettingVO(
    boolean enabled,
    IpAllowScope scope,
    List<SysIpBlockSettingVO.Rule> rules) implements Serializable {

    @Serial
    private static final long serialVersionUID = 6842719350481629417L;
}
