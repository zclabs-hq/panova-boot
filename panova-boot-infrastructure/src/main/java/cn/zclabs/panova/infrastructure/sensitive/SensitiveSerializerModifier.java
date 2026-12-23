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

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.BeanDescription;
import tools.jackson.databind.SerializationConfig;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.ser.BeanPropertyWriter;
import tools.jackson.databind.ser.ValueSerializerModifier;

import java.io.Serial;
import java.util.List;

/**
 * 扫描 Bean 属性，为所有带 {@link Sensitive} 注解的 {@link String} 字段设置 {@link SensitiveSerializer}
 * <p>
 * 在 Jackson 构建 Bean 序列化器时处理属性，不限定对象必须是 VO
 * 所有标注属性共用同一个授权器，具体授权在输出字段时判断，不固定在序列化器创建时
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Slf4j
public final class SensitiveSerializerModifier extends ValueSerializerModifier {

    /**
     * 序列化修改器的版本标识
     */
    @Serial
    private static final long serialVersionUID = -6639554559226306726L;

    /**
     * 为敏感字段序列化器提供查看原文的授权判断
     */
    private final UnmaskAuthorizer authorizer;

    /**
     * 构造修改器
     *
     * @param authorizer 判断是否可以输出明文；所有带 {@code @Sensitive} 的字段共用同一实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public SensitiveSerializerModifier(UnmaskAuthorizer authorizer) {
        this.authorizer = authorizer;
    }

    /**
     * 为带 {@link Sensitive} 的 {@link String} 属性替换序列化器；非 String 类型上的注解直接忽略，避免误用
     *
     * @param config         序列化配置
     * @param beanDesc       Bean 描述供应器
     * @param beanProperties 当前 Bean 的属性列表
     * @return {@link List} 处理后的属性列表（同入参实例）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @Override
    public List<BeanPropertyWriter> changeProperties(SerializationConfig config, BeanDescription.Supplier beanDesc,
                                                     List<BeanPropertyWriter> beanProperties) {
        beanProperties.forEach(this::assignSensitiveSerializer);
        return beanProperties;
    }

    /**
     * 为单个属性设置脱敏序列化器
     * <p>
     * 只处理带 Sensitive 注解的 String 属性，非 String 类型记录警告并保留原序列化器
     *
     * @param writer 当前属性写入器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @SuppressWarnings("unchecked")
    private void assignSensitiveSerializer(BeanPropertyWriter writer) {
        Sensitive sensitive = writer.getAnnotation(Sensitive.class);
        if (sensitive == null) {
            return;
        }
        Class<?> rawClass = writer.getType().getRawClass();
        if (rawClass != String.class) {
            log.warn("@Sensitive 只能用于 String 字段，已跳过脱敏: property={}, actualType={}", writer.getName(), rawClass.getSimpleName());
            return;
        }
        ValueSerializer<String> serializer = new SensitiveSerializer(sensitive.type(), authorizer);
        writer.assignSerializer((ValueSerializer<Object>) (ValueSerializer<?>) serializer);
    }
}
