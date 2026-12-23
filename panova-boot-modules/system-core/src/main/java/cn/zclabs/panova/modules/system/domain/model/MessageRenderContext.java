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

package cn.zclabs.panova.modules.system.domain.model;

import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;

import java.time.ZoneId;
import java.util.Locale;
import java.util.Map;

/**
 * 渲染一位接收人的消息所需的取值和格式
 *
 * @param definition 场景定义，用于查找变量声明
 * @param values     变量取值，含业务传入的变量和消息中心填充的内置变量
 * @param locale     接收人语言
 * @param zone       接收人时区
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public record MessageRenderContext(MessageSceneDefinition definition, Map<String, Object> values,
                                   Locale locale, ZoneId zone) {
}
