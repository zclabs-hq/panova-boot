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

package cn.zclabs.panova.modules.system.api.enums;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 登录标识统一格式：邮箱转小写，手机号转 E.164，格式不合法时返回空
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
class IdentityTypeTest {

    @Test
    void normalizeEmailTrimsAndLowercases() {
        assertThat(IdentityType.EMAIL.normalize("  ZhangSan@Example.COM ")).isEqualTo("zhangsan@example.com");
        assertThat(IdentityType.EMAIL.normalize("not-an-email")).isNull();
        assertThat(IdentityType.EMAIL.normalize("a@b")).isNull();
        assertThat(IdentityType.EMAIL.normalize(" ")).isNull();
    }

    @Test
    void normalizeEmailRespectsIdentityLengthLimit() {
        String email = "a@" + "b".repeat(122) + ".com";
        assertThat(IdentityType.EMAIL.normalize(email)).isEqualTo(email);
        assertThat(IdentityType.EMAIL.normalize("a@" + "b".repeat(123) + ".com")).isNull();
    }

    @Test
    void normalizePhoneToE164() {
        // 11 位中国大陆手机号补 +86，分隔符去掉
        assertThat(IdentityType.PHONE.normalize("138 0013-8000")).isEqualTo("+8613800138000");
        assertThat(IdentityType.PHONE.normalize("+86 138 0013 8000")).isEqualTo("+8613800138000");
        // 00 开头视为加号
        assertThat(IdentityType.PHONE.normalize("00852 1234 5678")).isEqualTo("+85212345678");
        assertThat(IdentityType.PHONE.normalize("(+1) 415-555-0100")).isEqualTo("+14155550100");
    }

    @Test
    void normalizePhoneRejectsInvalidNumbers() {
        assertThat(IdentityType.PHONE.normalize("12345")).isNull();
        assertThat(IdentityType.PHONE.normalize("23800138000")).isNull();
        assertThat(IdentityType.PHONE.normalize("+0123456789")).isNull();
        assertThat(IdentityType.PHONE.normalize("138abc")).isNull();
    }

    @Test
    void normalizeAccountKeepsInput() {
        assertThat(IdentityType.ACCOUNT.normalize("Admin")).isEqualTo("Admin");
        assertThat(IdentityType.ACCOUNT.isContact()).isFalse();
        assertThat(IdentityType.EMAIL.isContact()).isTrue();
        assertThat(IdentityType.PHONE.isContact()).isTrue();
    }

    @Test
    void oauthTypesMapToPluginProviders() {
        assertThat(IdentityType.oauthTypes()).containsExactly(IdentityType.WECOM, IdentityType.FEISHU,
            IdentityType.DINGTALK, IdentityType.WECHAT);
        assertThat(IdentityType.FEISHU.oauthProvider()).isEqualTo("feishu");
        assertThat(IdentityType.ofOAuthProvider("dingtalk")).isEqualTo(IdentityType.DINGTALK);
        assertThat(IdentityType.ofOAuthProvider("email")).isNull();
        assertThat(IdentityType.EMAIL.oauthProvider()).isNull();
        assertThat(IdentityType.WECOM.isOAuth()).isTrue();
        assertThat(IdentityType.WECOM.isContact()).isFalse();
    }

    @Test
    void normalizeOAuthSubjectTrimsAndLimitsLength() {
        assertThat(IdentityType.FEISHU.normalize(" on_union ")).isEqualTo("on_union");
        assertThat(IdentityType.WECOM.normalize("ZhangSan")).isEqualTo("ZhangSan");
        assertThat(IdentityType.DINGTALK.normalize("x".repeat(129))).isNull();
    }
    @Test
    void wechatSharesOneIdentityAcrossApps() {
        assertThat(IdentityType.ofOAuthProvider("wechat")).isSameAs(IdentityType.WECHAT);
        assertThat(IdentityType.WECHAT.normalize(" same-union ")).isEqualTo("same-union");
        assertThat(IdentityType.WECHAT.isContact()).isFalse();
    }

}
