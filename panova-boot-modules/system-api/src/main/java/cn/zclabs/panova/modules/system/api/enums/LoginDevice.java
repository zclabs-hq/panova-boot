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

package cn.zclabs.panova.modules.system.api.enums;

import cn.zclabs.panova.common.enums.ContractEnum;
import org.apache.commons.lang3.StringUtils;

import java.util.Arrays;
import java.util.Objects;

/**
 * 登录端类型：与 Sa-Token 多端登录的 {@code loginDevice} 字段一一对应
 * <p>
 * 未传或无法识别时按 {@link #WEB} 处理；保存设备类型用于管理员查看和下线指定设备
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@ContractEnum(dict = true)
public enum LoginDevice {

    /**
     * 浏览器登录（默认）
     */
    WEB,

    /**
     * 移动端 App（iOS / Android 原生或混合客户端）
     */
    MOBILE_APP,

    /**
     * 小程序（微信 / 支付宝等小程序宿主内运行的客户端）
     */
    MINI_PROGRAM,

    /**
     * PDA App（车间 / 仓库扫码终端等）
     */
    PDA_APP;

    /**
     * 根据编码获取枚举实例，编码不区分大小写
     *
     * @param code 端类型编码
     * @return {@link LoginDevice} 枚举实例；不存在或为空返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public static LoginDevice of(String code) {
        if (StringUtils.isBlank(code)) {
            return null;
        }
        String upper = code.trim().toUpperCase(java.util.Locale.ROOT);
        return Arrays.stream(values()).filter(d -> d.name().equals(upper)).findFirst().orElse(null);
    }

    /**
     * 解析设备类型；参数为空或无法识别时返回 {@link #WEB}，不因设备类型错误阻止登录
     *
     * @param code 端类型编码
     * @return {@link LoginDevice} 解析后的端类型，无法解析返回 {@link #WEB}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public static LoginDevice ofOrDefault(String code) {
        return Objects.requireNonNullElse(of(code), WEB);
    }
}
