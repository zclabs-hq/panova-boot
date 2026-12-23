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

import cn.zclabs.panova.common.enums.MessageChannel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 外部地址：规范化、格式校验、脱敏和去重键
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-05
 */
class MessageAddressTest {

    @Test
    void emailIsTrimmedAndLowercased() {
        MessageAddress address = MessageAddress.of(MessageChannel.EMAIL, "  Finance@Example.COM ");

        assertEquals("finance@example.com", address.value());
        assertEquals("f****@example.com", address.mask());
    }

    @Test
    void emailRespectsMessageAddressLengthLimit() {
        String email = "a@" + "b".repeat(248) + ".com";
        assertEquals(email, MessageAddress.of(MessageChannel.EMAIL, email).value());
        assertNull(MessageAddress.of(MessageChannel.EMAIL, "a@" + "b".repeat(249) + ".com"));
    }

    @Test
    void phoneSeparatorsAreRemoved() {
        MessageAddress address = MessageAddress.of(MessageChannel.SMS, "+86 138-0013-8000");

        assertEquals("+8613800138000", address.value());
        assertEquals("+86****8000", address.mask());
        assertEquals("123456", MessageAddress.of(MessageChannel.SMS, "123456").value());
    }

    @Test
    void illegalAddressesAreRejected() {
        assertNull(MessageAddress.of(MessageChannel.EMAIL, "finance.example.com"));
        assertNull(MessageAddress.of(MessageChannel.EMAIL, "a@b"));
        assertNull(MessageAddress.of(MessageChannel.SMS, "1380013800a"));
        assertNull(MessageAddress.of(MessageChannel.SMS, "12345"));
        assertNull(MessageAddress.of(MessageChannel.IN_APP, "finance@example.com"));
        assertNull(MessageAddress.of(MessageChannel.EMAIL, " "));
    }

    @Test
    void keyDistinguishesChannels() {
        MessageAddress email = MessageAddress.of(MessageChannel.EMAIL, "a@example.com");
        MessageAddress same = MessageAddress.of(MessageChannel.EMAIL, "A@example.com");

        assertEquals(email.key(), same.key());
        assertNotEquals(email.key(), MessageAddress.of(MessageChannel.SMS, "13800138000").key());
    }
}
