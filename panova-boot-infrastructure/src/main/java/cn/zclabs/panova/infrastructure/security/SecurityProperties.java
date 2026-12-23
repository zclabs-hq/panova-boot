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

package cn.zclabs.panova.infrastructure.security;

import jakarta.validation.Valid;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.Set;

/**
 * 应用安全配置，包含字段脱敏白名单、密钥配置的主密钥和登录人机验证的签名密钥
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "panova.security")
public class SecurityProperties {

    /**
     * 字段脱敏相关配置（{@code panova.security.field-masking.*}）
     *
     * @since 1.0.0 - 2026-03-01
     */
    @Valid
    private FieldMasking fieldMasking = new FieldMasking();

    /**
     * 加密保存在数据库中的密钥配置（例如存储凭据）所用的主密钥（{@code panova.security.secret-key}），
     * 至少 32 个字符；未配置时不能保存或读取这类密钥，主密钥丢失后需重新填写各项密钥
     *
     * @since 1.0.0 - 2026-03-01
     */
    private String secretKey;

    /**
     * 登录人机验证的签名密钥（{@code panova.security.captcha-hmac-key}），至少 32 个字符；
     * 用于签名和校验浏览器自动计算的参数及结果，行为验证码不使用该密钥
     * 与 {@link #secretKey} 分开配置，轮换时只会让未完成的安全校验参数失效；未配置时每次启动随机生成，只适用于单实例
     *
     * @since 1.0.0 - 2026-03-01
     */
    private String captchaHmacKey;

    /**
     * 字段脱敏配置分组：用于声明哪些角色可解除序列化层脱敏
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Getter
    @Setter
    public static class FieldMasking {

        /**
         * 解除脱敏的角色白名单，用户拥有其中任一角色时可见 Sensitive 字段原值
         * 配置新集合会替换默认集合，如需保留平台管理员应同时配置 PLATFORM_ADMIN
         *
         * @since 1.0.0 - 2026-03-01
         */
        private Set<String> unmaskRoleCodes = Set.of("PLATFORM_ADMIN");
    }
}
