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

package cn.zclabs.panova.modules.system.infrastructure.message;

import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

/**
 * 消息地址的加密和解密
 * <p>
 * 外部邮箱、手机号只保存密文；场景规则、联系人快照和投递行共用这里，解密失败统一提示主密钥问题
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@Component
@RequiredArgsConstructor
public class MessageAddressCipher {

    private final SecretCipher secretCipher;

    /**
     * 加密地址，去掉首尾空白
     *
     * @param raw 原始地址
     * @return {@link String} 密文；地址为空时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public String encrypt(String raw) {
        return StringUtils.isBlank(raw) ? null : secretCipher.encrypt(raw.strip());
    }

    /**
     * 解密已保存的地址
     *
     * @param cipher 密文
     * @return {@link String} 明文；密文为空时为空
     * @throws BizException 主密钥未配置或已变更时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public String decrypt(String cipher) {
        if (cipher == null) {
            return null;
        }
        try {
            return secretCipher.decrypt(cipher);
        } catch (IllegalStateException ex) {
            throw BizException.i18n(ResultCode.BAD_REQUEST, "message.rule.address.decrypt-failed", ex);
        }
    }
}
