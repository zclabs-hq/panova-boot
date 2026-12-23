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

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * 金额变量的取值，按接收人的语言和币种格式化，例如 {@code ¥12,800.00}
 *
 * @param amount   金额
 * @param currency ISO 4217 币种代码，例如 {@code CNY}
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public record MessageMoneyDTO(BigDecimal amount, String currency) implements Serializable {

    @Serial
    private static final long serialVersionUID = -9199391019362259754L;

    /**
     * 金额和币种都不能为空
     *
     * @param amount   金额
     * @param currency 币种代码
     */
    public MessageMoneyDTO {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(currency, "currency");
    }

    /**
     * 创建金额变量
     *
     * @param amount   金额
     * @param currency 币种代码，例如 {@code CNY}
     * @return {@link MessageMoneyDTO} 金额
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public static MessageMoneyDTO of(BigDecimal amount, String currency) {
        return new MessageMoneyDTO(amount, currency);
    }
}
