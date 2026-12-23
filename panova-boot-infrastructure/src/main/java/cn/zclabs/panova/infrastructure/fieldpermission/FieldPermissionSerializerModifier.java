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

package cn.zclabs.panova.infrastructure.fieldpermission;

import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import org.springframework.core.annotation.AnnotationUtils;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.BeanDescription;
import tools.jackson.databind.SerializationConfig;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.introspect.BeanPropertyDefinition;
import tools.jackson.databind.ser.BeanPropertyWriter;
import tools.jackson.databind.ser.PropertyFilter;
import tools.jackson.databind.ser.PropertyWriter;
import tools.jackson.databind.ser.ValueSerializerModifier;
import tools.jackson.databind.ser.jdk.MapSerializer;
import tools.jackson.databind.ser.std.SimpleBeanPropertyFilter;
import tools.jackson.databind.util.NameTransformer;

import java.io.Serial;
import java.util.*;

/**
 * Jackson 3 字段级权限序列化修改器
 * <p>
 * 对标注 {@link FieldPermissionResource} 的对象，隐藏的固定字段输出 {@code null}，
 * 扩展字段只输出当前用户可见的键
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
public final class FieldPermissionSerializerModifier extends ValueSerializerModifier {

    /**
     * 序列化修改器的版本标识
     */
    @Serial
    private static final long serialVersionUID = 4326072368292229957L;

    /**
     * 字段级权限授权器，所有受控属性共用同一实例
     */
    private final FieldPermissionAuthorizer authorizer;

    /**
     * 构造字段级权限序列化修改器
     *
     * @param authorizer 字段权限授权器，为空时所有字段均放行
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public FieldPermissionSerializerModifier(FieldPermissionAuthorizer authorizer) {
        this.authorizer = Objects.requireNonNullElse(authorizer, FieldPermissionAuthorizer.ALLOW_ALL);
    }

    /**
     * 为固定受控字段和扩展字段挂载权限检查
     *
     * @param config         序列化配置
     * @param beanDesc       Bean 描述供应器
     * @param beanProperties 当前 Bean 的属性写入器列表
     * @return {@link List} 处理后的属性写入器列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Override
    public List<BeanPropertyWriter> changeProperties(SerializationConfig config, BeanDescription.Supplier beanDesc,
                                                     List<BeanPropertyWriter> beanProperties) {
        FieldPermissionResource resource = AnnotationUtils.findAnnotation(beanDesc.getBeanClass(),
            FieldPermissionResource.class);
        if (resource == null) {
            return beanProperties;
        }
        String resourceCode = resource.resourceCode();
        Map<String, String> javaFieldKeys = mapJavaFieldKeys(beanDesc);
        beanProperties.replaceAll(writer -> writer.getAnnotation(FieldProtected.class) != null
            || writer.getAnnotation(FieldProtectedExtFields.class) != null
            ? new HiddenAwareBeanPropertyWriter(
            writer,
            resourceCode,
            javaFieldKeys.getOrDefault(writer.getName(), writer.getName()),
            authorizer)
            : writer);
        return beanProperties;
    }

    /**
     * 建立序列化输出字段名到 Java 属性名的映射，避免 {@code @JsonProperty} 或命名策略别名绕过字段权限匹配
     *
     * @param beanDesc Bean 描述供应器
     * @return {@link Map} 输出属性名到 Java 字段键的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static Map<String, String> mapJavaFieldKeys(BeanDescription.Supplier beanDesc) {
        Map<String, String> fieldKeys = new HashMap<>();
        for (BeanPropertyDefinition property : beanDesc.get().findProperties()) {
            String externalName = property.getName();
            if (externalName == null) {
                continue;
            }
            String javaName = property.getField() != null
                ? property.getField().getName()
                : property.getInternalName();
            if (javaName != null) {
                fieldKeys.putIfAbsent(externalName, javaName);
            }
        }
        return fieldKeys;
    }

    /**
     * 判断属性是否仅由字段权限控制输出，供已完成权限筛选的导出流程使用
     *
     * @param writer Jackson 属性写入器
     * @return {@code boolean} 当前写入器只负责字段权限时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public static boolean isPermissionWriter(BeanPropertyWriter writer) {
        return writer instanceof HiddenAwareBeanPropertyWriter;
    }

    /**
     * 固定字段隐藏时写入空值，扩展字段由 Jackson 在写入每个键时过滤
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private static final class HiddenAwareBeanPropertyWriter extends BeanPropertyWriter {

        /**
         * 所属字段权限资源编码
         */
        private final String resourceCode;

        /**
         * 受控字段键
         */
        private final String fieldKey;

        /**
         * 字段级权限授权器
         */
        private final FieldPermissionAuthorizer authorizer;

        /**
         * 基于原属性写入器构建受控写入器
         *
         * @param base         原属性写入器
         * @param resourceCode 资源编码
         * @param fieldKey     受控字段键
         * @param authorizer   字段级权限授权器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-05
         */
        private HiddenAwareBeanPropertyWriter(BeanPropertyWriter base, String resourceCode, String fieldKey,
                                              FieldPermissionAuthorizer authorizer) {
            super(base);
            this.resourceCode = resourceCode;
            this.fieldKey = fieldKey;
            this.authorizer = authorizer;
        }

        @Override
        public void serializeAsProperty(Object bean, JsonGenerator gen, SerializationContext prov) throws Exception {
            // 属性写入器跨请求共享，权限只保存在本次响应的序列化上下文中
            Object rule = prov.getAttribute(this);
            if (rule == null) {
                rule = getAnnotation(FieldProtectedExtFields.class) == null
                    ? authorizer.getLevel(resourceCode, fieldKey) : extFieldFilter();
                prov.setAttribute(this, rule);
            }
            if (rule == FieldPermissionLevel.HIDDEN) {
                gen.writeName(getName());
                gen.writeNull();
            } else if (rule instanceof PropertyFilter filter) {
                if (!(get(bean) instanceof Map<?, ?> fields)) {
                    gen.writeName(getName());
                    gen.writeNull();
                    return;
                }
                // 使用属性原有的内容转换器，保留大整数和小数的字符串精度
                ValueSerializer<?> serializer = _serializer != null
                    ? _serializer : prov.findPrimaryPropertySerializer(getType(), this);
                if (!(serializer instanceof MapSerializer mapSerializer)) {
                    prov.reportBadDefinition(getType(), "扩展字段必须使用 Map 序列化器");
                    return;
                }
                gen.writeName(getName());
                gen.writeStartObject(fields);
                mapSerializer.serializeFilteredEntries(fields, gen, prov, filter, null);
                gen.writeEndObject();
            } else {
                super.serializeAsProperty(bean, gen, prov);
            }
        }

        /**
         * 一次响应共用一份扩展字段过滤规则，写入 JSON 时直接跳过不可见的键
         *
         * @return {@link PropertyFilter} 当前用户可见的扩展字段
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-20
         */
        private PropertyFilter extFieldFilter() {
            var visible = authorizer.visibleCustomFieldKeys(resourceCode);
            if (visible.isPresent()) {
                return SimpleBeanPropertyFilter.filterOutAllExcept(visible.get());
            }
            Set<String> hidden = FieldPermissionAuthorizer.hiddenFieldKeys(authorizer.getResourceLevels(resourceCode));
            return new SimpleBeanPropertyFilter() {
                @Override
                protected boolean include(PropertyWriter writer) {
                    return FieldPermissionAuthorizer.isExtKeyVisible(writer.getName(), null, hidden);
                }
            };
        }

        @Override
        public BeanPropertyWriter rename(NameTransformer transformer) {
            return new HiddenAwareBeanPropertyWriter(super.rename(transformer), resourceCode, fieldKey, authorizer);
        }
    }
}
