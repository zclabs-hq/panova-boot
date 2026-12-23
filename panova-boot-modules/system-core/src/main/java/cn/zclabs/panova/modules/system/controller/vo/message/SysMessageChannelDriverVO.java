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

package cn.zclabs.panova.modules.system.controller.vo.message;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * 已启用的渠道驱动及其配置项，前端据此渲染渠道账号表单
 *
 * @param provider    驱动标识
 * @param channelType 渠道类型
 * @param fields      配置项
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
public record SysMessageChannelDriverVO(String provider, String channelType, List<Field> fields) {

    /**
     * 驱动配置项；显示名称由前端按驱动和键翻译
     *
     * @param key              配置键
     * @param type             取值类型
     * @param required         是否必填
     * @param secret           是否密钥
     * @param defaultValue     默认值
     * @param options          单选项的可选值
     * @param visibleWhenKey   条件展示依赖的配置键，为空表示始终展示
     * @param visibleWhenValue 条件展示依赖的配置取值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    @Schema(name = "SysMessageChannelDriverVO.Field")
    public record Field(String key, String type, boolean required, boolean secret, String defaultValue,
                        List<String> options, String visibleWhenKey, String visibleWhenValue) {
    }
}
