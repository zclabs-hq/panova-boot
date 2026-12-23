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

package cn.zclabs.panova.plugins.message.channel.api.model;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageChannelConfigDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 渠道整数配置：未填写取默认值，非数字、溢出和超出范围都视为配置错误
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-05
 */
class MessageChannelConfigTest {

    /** 配置键 */
    private static final String KEY = "port";

    @BeforeEach
    void setUp() {
        StaticMessageSource source = new StaticMessageSource();
        source.setUseCodeAsDefaultMessage(true);
        new I18nUtils(source);
    }

    @Test
    void integerUsesDefaultWhenMissingAndTrimsValue() {
        assertEquals(25, new MessageChannelConfigDTO(Map.of()).integer(KEY, 25, 1, 65535));
        assertEquals(465, new MessageChannelConfigDTO(Map.of(KEY, " 465 ")).integer(KEY, 25, 1, 65535));
    }

    @Test
    void integerRejectsInvalidValues() {
        for (String value : new String[]{"abc", "1.5", "99999999999", "0", "65536"}) {
            MessageChannelConfigDTO config = new MessageChannelConfigDTO(Map.of(KEY, value));
            BizException ex = assertThrows(BizException.class, () -> config.integer(KEY, 25, 1, 65535), value);
            assertEquals("common.field.invalid", ex.getMessageKey(), value);
        }
    }
}
