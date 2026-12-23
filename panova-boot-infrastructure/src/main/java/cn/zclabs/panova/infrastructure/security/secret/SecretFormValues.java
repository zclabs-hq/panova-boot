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

package cn.zclabs.panova.infrastructure.security.secret;

import java.util.Map;

/**
 * 合并表单提交值与已保存密文后的配置，由 {@link SecretCipher#merge} 生成，各映射保持字段定义顺序
 *
 * @param plain     非密钥字段，按明文保存
 * @param encrypted 密钥字段的密文，按密文保存
 * @param values    全部字段的明文，仅用于本次创建连接或校验，不得保存或返回前端
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
public record SecretFormValues(Map<String, String> plain, Map<String, String> encrypted,
                               Map<String, String> values) {
}
