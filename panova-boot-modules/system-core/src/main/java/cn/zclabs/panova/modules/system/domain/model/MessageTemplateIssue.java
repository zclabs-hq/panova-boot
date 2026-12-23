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

/**
 * 一份场景配置中不满足场景要求的可用模板，场景页面据此标记，启动时据此告警
 *
 * @param tenantId     场景配置所属工作区，平台为空
 * @param sceneCode    场景编码
 * @param templateCode 模板编码
 * @param reason       不满足的原因，已按当前语言翻译
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public record MessageTemplateIssue(Long tenantId, String sceneCode, String templateCode, String reason) {
}
