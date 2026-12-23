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

package cn.zclabs.panova.modules.system.domain.valueobject;

import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;

/**
 * 保存在消息中的外部联系人，地址只保存密文和脱敏值；到点准备时解密
 *
 * @param name        姓名
 * @param emailCipher 邮箱密文，没有时为空
 * @param emailMask   邮箱脱敏值
 * @param phoneCipher 手机号密文，没有时为空
 * @param phoneMask   手机号脱敏值
 * @param locale      联系人语言，没有时使用模板默认语言
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Builder
public record MessageStoredContact(String name, String emailCipher, String emailMask, String phoneCipher,
                                   String phoneMask, String locale) implements Serializable {

    @Serial
    private static final long serialVersionUID = 6619649794787203807L;
}
