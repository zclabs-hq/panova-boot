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

package cn.zclabs.panova.common.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 邮箱格式统一与校验
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
class EmailUtilsTest {

    @Test
    void trimsAndLowercasesEmail() {
        assertThat(EmailUtils.normalize("  User+Tag@Example.COM ")).isEqualTo("user+tag@example.com");
        assertThat(EmailUtils.normalize("\u2003I@EXAMPLE.COM\u2003")).isEqualTo("i@example.com");
    }

    @Test
    void rejectsBlankAndInvalidEmail() {
        assertThat(EmailUtils.normalize(null)).isNull();
        assertThat(EmailUtils.normalize(" ")).isNull();
        assertThat(EmailUtils.normalize("not-an-email")).isNull();
        assertThat(EmailUtils.normalize("a@b")).isNull();
        assertThat(EmailUtils.normalize("a b@example.com")).isNull();
        assertThat(EmailUtils.normalize("a@@example.com")).isNull();
    }

    @Test
    void limitsLocalPartButLeavesTotalLengthToCaller() {
        assertThat(EmailUtils.normalize("a".repeat(64) + "@example.com"))
            .isEqualTo("a".repeat(64) + "@example.com");
        assertThat(EmailUtils.normalize("a".repeat(65) + "@example.com")).isNull();
        String longEmail = "a@" + "b".repeat(249) + ".com";
        assertThat(EmailUtils.normalize(longEmail)).isEqualTo(longEmail);
    }
}
