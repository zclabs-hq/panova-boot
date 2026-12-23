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

package cn.zclabs.panova.infrastructure.security.xss;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * HTML 转义：五个特殊字符的实体与改用 Guava 前一致，空值原样返回
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class XssUtilsTest {

    @Test
    void escapesHtmlSpecialCharacters() {
        assertEquals("&lt;a href=&quot;x&quot; title=&#39;t&#39;&gt;A &amp; B&lt;/a&gt;",
            XssUtils.escape("<a href=\"x\" title='t'>A & B</a>"));
        assertEquals("普通文本 123", XssUtils.escape("普通文本 123"));
    }

    @Test
    void returnsNullAndEmptyAsIs() {
        assertNull(XssUtils.escape(null));
        assertEquals("", XssUtils.escape(""));
    }
}
