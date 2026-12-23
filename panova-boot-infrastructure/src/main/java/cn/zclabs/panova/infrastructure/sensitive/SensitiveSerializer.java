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

package cn.zclabs.panova.infrastructure.sensitive;

import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

/**
 * 字段脱敏 Jackson 序列化器
 * <p>
 * 每次输出时调用授权器，允许时写入原值，拒绝时按 SensitiveType 生成掩码
 * 不捕获授权器异常，实现方须在判断失败时返回 false，否则异常会中断序列化
 * 本序列化器由 SensitiveSerializerModifier 分配给标注字段，无需另加 JsonSerialize
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
public final class SensitiveSerializer extends ValueSerializer<String> {

    /**
     * 当前字段使用的脱敏类型
     */
    private final SensitiveType type;

    /**
     * 序列化时判断当前用户是否可查看原文
     */
    private final UnmaskAuthorizer authorizer;

    /**
     * 构造序列化器
     *
     * @param type       字段脱敏类型，来自字段上的 {@code @Sensitive}
     * @param authorizer 判断是否可以输出明文；序列化时会频繁调用，实现必须快速且线程安全
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public SensitiveSerializer(SensitiveType type, UnmaskAuthorizer authorizer) {
        this.type = type;
        this.authorizer = authorizer;
    }

    /**
     * 输出字段值：授权通过写明文，否则写脱敏后的字符串；空值由 Jackson 框架走 nullSerializer 处理
     *
     * @param value 字段值（已由 Jackson 过滤掉 null，可直接写）
     * @param gen   Jackson 生成器
     * @param ctxt  序列化上下文
     * @throws JacksonException 序列化异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @Override
    public void serialize(String value, JsonGenerator gen, SerializationContext ctxt) throws JacksonException {
        if (authorizer.canUnmask(type)) {
            gen.writeString(value);
            return;
        }
        gen.writeString(type.mask(value));
    }
}
