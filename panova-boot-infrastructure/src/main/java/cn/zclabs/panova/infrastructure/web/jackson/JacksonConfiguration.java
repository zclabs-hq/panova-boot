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

package cn.zclabs.panova.infrastructure.web.jackson;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.util.DateTimeUtils;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionSerializerModifier;
import cn.zclabs.panova.infrastructure.sensitive.DefaultUnmaskAuthorizer;
import cn.zclabs.panova.infrastructure.sensitive.SensitiveSerializerModifier;
import cn.zclabs.panova.infrastructure.sensitive.UnmaskAuthorizer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.*;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.ext.javatime.deser.LocalDateDeserializer;
import tools.jackson.databind.ext.javatime.deser.LocalDateTimeDeserializer;
import tools.jackson.databind.ext.javatime.deser.LocalTimeDeserializer;
import tools.jackson.databind.ext.javatime.ser.LocalDateSerializer;
import tools.jackson.databind.ext.javatime.ser.LocalDateTimeSerializer;
import tools.jackson.databind.ext.javatime.ser.LocalTimeSerializer;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.BeanPropertyWriter;
import tools.jackson.databind.ser.ValueSerializerModifier;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.io.Serial;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * 配置 JSON 的 Long 字符串、日期时间、Bean 空值和敏感字段输出规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
@Configuration(proxyBeanMethods = false)
public class JacksonConfiguration {

    /**
     * 注册 Long、时间、Bean 空值和 {@link cn.zclabs.panova.infrastructure.sensitive.Sensitive} 字段的序列化规则
     *
     * @param unmaskAuthorizerProvider 判断是否可以输出明文；未提供时使用 {@link DefaultUnmaskAuthorizer}
     * @return {@link JsonMapperBuilderCustomizer} 自定义配置器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    @Bean
    public JsonMapperBuilderCustomizer jsonMapperBuilderCustomizer(
        ObjectProvider<UnmaskAuthorizer> unmaskAuthorizerProvider) {
        UnmaskAuthorizer authorizer = unmaskAuthorizerProvider.getIfAvailable(DefaultUnmaskAuthorizer::new);
        return jsonMapperBuilder -> {
            SimpleModule module = new SimpleModule("global-serialization-module");

            // 1. 处理 long 精度问题，装箱 Long 统一转字符串
            module.addSerializer(Long.class, ToStringSerializer.instance);

            // 2. 统一日期时间的序列化与反序列化格式
            module.addSerializer(LocalDate.class, new LocalDateSerializer(DateTimeUtils.DEFAULT_DATE_FORMATTER));
            module.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(DateTimeUtils.DEFAULT_DATE_TIME_FORMATTER));
            module.addSerializer(LocalTime.class, new LocalTimeSerializer(DateTimeUtils.DEFAULT_TIME_FORMATTER));
            module.addSerializer(Instant.class, InstantIsoSerializer.INSTANCE);
            module.addDeserializer(Instant.class, InstantOffsetDeserializer.INSTANCE);
            module.addDeserializer(LocalDate.class, new LocalDateDeserializer(DateTimeUtils.DEFAULT_DATE_FORMATTER));
            module.addDeserializer(LocalDateTime.class, new LocalDateTimeDeserializer(DateTimeUtils.DEFAULT_DATE_TIME_FORMATTER));
            module.addDeserializer(LocalTime.class, new LocalTimeDeserializer(DateTimeUtils.DEFAULT_TIME_FORMATTER));

            // 3. 统一空值的输出格式
            module.setSerializerModifier(new CommonNullValueSerializerModifier());

            // 4. 为带 @Sensitive 注解的 String 字段设置脱敏序列化器
            SimpleModule sensitiveModule = new SimpleModule("sensitive-mask-module");
            sensitiveModule.setSerializerModifier(new SensitiveSerializerModifier(authorizer));

            jsonMapperBuilder.addModule(module);
            jsonMapperBuilder.addModule(sensitiveModule);
            jsonMapperBuilder.disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS);
        };
    }

    /**
     * 注册字段级权限序列化修改器，对标注 {@link cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionResource}
     * 与 {@link cn.zclabs.panova.infrastructure.fieldpermission.FieldProtected} 的属性按当前角色权限隐藏输出
     *
     * @param fieldPermissionAuthorizerProvider 字段权限授权器，未提供时使用默认的 ALLOW_ALL 实现
     * @return {@link JsonMapperBuilderCustomizer} 自定义配置器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Bean
    public JsonMapperBuilderCustomizer fieldPermissionJsonMapperBuilderCustomizer(
        ObjectProvider<FieldPermissionAuthorizer> fieldPermissionAuthorizerProvider) {
        FieldPermissionAuthorizer authorizer = fieldPermissionAuthorizerProvider
            .getIfAvailable(() -> FieldPermissionAuthorizer.ALLOW_ALL);
        return jsonMapperBuilder -> {
            SimpleModule fieldPermissionModule = new SimpleModule("field-permission-module");
            fieldPermissionModule.setSerializerModifier(new FieldPermissionSerializerModifier(authorizer));
            jsonMapperBuilder.addModule(fieldPermissionModule);
        };
    }

    /**
     * 属性级空值序列化修改器：String → ""，Boolean → false，Number → ""
     *
     * @since 1.0.0 - 2026-01-10
     */
    private static final class CommonNullValueSerializerModifier extends ValueSerializerModifier {

        /**
         * 序列化修改器的序列化版本
         */
        @Serial
        private static final long serialVersionUID = 8565237483456149567L;

        /**
         * 为字符串、布尔和数值属性指定既定空值输出规则，其他类型保留默认序列化
         *
         * @param writer 当前响应属性的序列化写入器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-10
         */
        private static void assignNullSerializer(BeanPropertyWriter writer) {
            if (writer.hasNullSerializer()) {
                return;
            }
            Class<?> rawClass = writer.getType().getRawClass();
            if (rawClass == null) {
                return;
            }
            if (String.class.isAssignableFrom(rawClass)) {
                writer.assignNullSerializer(EmptyStringJsonSerializer.INSTANCE);
            } else if (Boolean.class.isAssignableFrom(rawClass)) {
                writer.assignNullSerializer(FalseBooleanJsonSerializer.INSTANCE);
            } else if (Number.class.isAssignableFrom(rawClass)) {
                writer.assignNullSerializer(EmptyStringJsonSerializer.INSTANCE);
            }
        }

        /**
         * 为 Bean 属性分配空值序列化器，保留属性列表及其他序列化规则
         * 根对象和集合元素的 null 不在此方法中处理
         *
         * @param config         当前序列化配置
         * @param beanDesc       当前 Bean 元数据提供者
         * @param beanProperties 已收集的属性写入器
         * @return {@link List} 已分配空值规则的原属性列表
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-10
         */
        @Override
        public List<BeanPropertyWriter> changeProperties(SerializationConfig config, BeanDescription.Supplier beanDesc,
                                                         List<BeanPropertyWriter> beanProperties) {
            beanProperties.forEach(CommonNullValueSerializerModifier::assignNullSerializer);
            return beanProperties;
        }
    }

    /**
     * 空字符串序列化器（null → ""）
     *
     * @since 1.0.0 - 2026-01-10
     */
    private static final class EmptyStringJsonSerializer extends ValueSerializer<Object> {

        /**
         * 空字符串输出策略的无状态共享实例
         */
        private static final EmptyStringJsonSerializer INSTANCE = new EmptyStringJsonSerializer();

        /**
         * 忽略传入值，写出空字符串，供 String 和 Number 属性的空值规则使用
         *
         * @param value       待输出的空属性值
         * @param gen         JSON 生成器
         * @param serializers 序列化上下文
         * @throws JacksonException JSON 写出失败
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-10
         */
        @Override
        public void serialize(Object value, JsonGenerator gen, SerializationContext serializers)
            throws JacksonException {
            gen.writeString(Chars.EMPTY);
        }
    }

    /**
     * 布尔 false 序列化器（null → false）
     *
     * @since 1.0.0 - 2026-01-10
     */
    private static final class FalseBooleanJsonSerializer extends ValueSerializer<Object> {

        /**
         * 布尔空值输出策略的无状态共享实例
         */
        private static final FalseBooleanJsonSerializer INSTANCE = new FalseBooleanJsonSerializer();

        /**
         * 忽略传入值，写出 false，供 Boolean 属性的空值规则使用
         *
         * @param value       待输出的空属性值
         * @param gen         JSON 生成器
         * @param serializers 序列化上下文
         * @throws JacksonException JSON 写出失败
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-10
         */
        @Override
        public void serialize(Object value, JsonGenerator gen, SerializationContext serializers)
            throws JacksonException {
            gen.writeBoolean(false);
        }
    }

    /**
     * 按当前线程用户时区将 Instant 输出为带偏移的 ISO 8601，保留小数精度
     * JsonUtils 的独立映射器不使用此配置
     *
     * @since 1.0.0 - 2026-01-10
     */
    private static final class InstantIsoSerializer extends ValueSerializer<Instant> {

        /**
         * 统一 Instant 传输格式的无状态共享实例
         */
        private static final InstantIsoSerializer INSTANCE = new InstantIsoSerializer();

        /**
         * 按当前线程上的用户时区写出偏移文本；不读取序列化器字段里缓存的时区
         *
         * @param value       时间点
         * @param gen         JSON 生成器
         * @param serializers 序列化上下文
         * @throws JacksonException 写出失败时抛出
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-10
         */
        @Override
        public void serialize(Instant value, JsonGenerator gen, SerializationContext serializers)
            throws JacksonException {
            gen.writeString(TimeZones.formatOffset(value, TimeZones.zoneOf(UserContextHolder.get().timeZone())));
        }
    }

    /**
     * 入参接受带 Z 或数字偏移的时间点，拒绝没有时区的日期时间
     *
     * @since 1.0.0 - 2026-01-10
     */
    private static final class InstantOffsetDeserializer extends ValueDeserializer<Instant> {

        /**
         * 统一 Instant 入参解析的无状态共享实例
         */
        private static final InstantOffsetDeserializer INSTANCE = new InstantOffsetDeserializer();

        /**
         * 解析非空 JSON 时间值，仅接受带时区的字符串
         *
         * @param parser  当前 JSON 解析器
         * @param context 反序列化上下文
         * @return {@link Instant} 对应时间点
         * @throws JacksonException 字符串为空、缺少偏移量或 JSON 类型不符
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-10
         */
        @Override
        public Instant deserialize(JsonParser parser, DeserializationContext context) throws JacksonException {
            if (parser.currentToken() != JsonToken.VALUE_STRING) {
                throw context.weirdStringException(parser.getValueAsString(), Instant.class, "时间点必须是带时区的字符串");
            }
            String text = parser.getString();
            try {
                return TimeZones.parseInstant(text);
            } catch (DateTimeParseException exception) {
                throw context.weirdStringException(text, Instant.class, "时间点必须带 Z 或数字偏移");
            }
        }
    }
}
