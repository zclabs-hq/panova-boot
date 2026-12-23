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

package cn.zclabs.panova.modules.system.api.message.dto;

/**
 * 场景可用的预置或关联模板，未指定模板时使用当前默认模板
 *
 * @param code            模板编码，传给 {@code MessageSendCommandDTO.template(String)}
 * @param name            模板名称，按当前语言显示
 * @param defaultTemplate 是否为场景当前的默认模板
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public record MessageTemplateOptionDTO(String code, String name, boolean defaultTemplate) {
}
