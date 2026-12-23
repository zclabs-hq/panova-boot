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

import cn.zclabs.panova.common.exception.BizException;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.*;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.cfg.JsonNodeFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.databind.type.LogicalType;
import tools.jackson.databind.type.TypeFactory;
import tools.jackson.databind.util.StdConverter;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.*;
import java.util.stream.StreamSupport;

/**
 * JSON 工具类，基于 Jackson 封装常用序列化/反序列化操作
 * <p>
 * 使用独立创建的 Jackson 映射器处理缓存和内部数据，不继承 Web 响应的脱敏、时间格式等配置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
@Slf4j
public final class JsonUtils {

    /**
     * 工具类独立使用的 JSON 映射器，不继承 Spring 容器中的 Web 序列化配置
     */
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    /**
     * 键为文本、值为任意类型的映射类型，供 {@link #toObjectMap(String)} 转换使用
     */
    private static final JavaType MAP_TYPE = MAPPER.getTypeFactory()
        .constructMapType(LinkedHashMap.class, String.class, Object.class);

    /**
     * 动态字段和流程变量共用的读取器，小数直接读为 BigDecimal，整数仍按大小选择类型
     */
    private static final ObjectReader EXACT_DECIMAL_MAP_READER = MAPPER.readerFor(MAP_TYPE)
        .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);

    /**
     * JSON 树按字段名递归排序，数组保留原顺序
     */
    private static final JsonMapper SORTED_MAPPER = JsonMapper.builder()
        .enable(JsonNodeFeature.WRITE_PROPERTIES_SORTED)
        .build();

    /**
     * 严格对象绑定，拒绝未知字段、基本类型 null 和标量类型转换
     */
    private static final JsonMapper STRICT_BINDER = JsonMapper.builder()
        .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
        .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
        .withCoercionConfig(LogicalType.Textual, config -> config
            .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
            .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
            .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
        .build();

    private JsonUtils() {
    }

    /**
     * 将 JSON 树按字段名递归排序后紧凑输出，数组保留原顺序
     *
     * @param node JSON 树
     * @return {@link String} 排序后的 JSON
     * @throws JacksonException 序列化失败时抛出，由调用方决定如何处理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static String toSortedJson(JsonNode node) {
        return SORTED_MAPPER.writeValueAsString(node);
    }

    /**
     * 严格绑定 JSON 树，拒绝未知字段、基本类型 null 和字符串与数字等标量之间的转换
     *
     * @param node JSON 树
     * @param type 目标类型
     * @param <T>  目标泛型
     * @return {@code T} 绑定结果
     * @throws JacksonException 绑定失败时抛出，保留字段路径供调用方报告错误
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static <T> T treeToValueStrict(JsonNode node, Class<T> type) {
        return STRICT_BINDER.treeToValue(node, type);
    }

    /**
     * 对象序列化为 JSON 字符串
     *
     * @param obj 待序列化对象
     * @return {@link String} JSON 字符串；序列化失败返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static String toJson(Object obj) {
        if (obj == null) {
            return null;
        }

        try {
            return MAPPER.writeValueAsString(obj);
        } catch (Exception ex) {
            // 序列化失败，记录日志并返回 null
            log.error("JSON 序列化失败: {}", obj.getClass().getSimpleName(), ex);
            return null;
        }
    }

    /**
     * 对象序列化为 JSON 字符串，空对象引用或序列化失败时返回调用方指定的默认值
     *
     * @param obj          待序列化对象
     * @param defaultValue 结果为 null 时使用的默认 JSON 文本
     * @return {@link String} JSON 字符串或默认值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static String toJson(Object obj, String defaultValue) {
        String json = toJson(obj);
        return ObjectUtils.getIfNull(json, defaultValue);
    }

    /**
     * JSON 字符串反序列化为对象
     *
     * @param json  JSON 字符串
     * @param clazz 目标类型
     * @param <T>   目标泛型
     * @return {@code T} 反序列化对象；失败返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static <T> T fromJson(String json, Class<T> clazz) {
        if (StringUtils.isBlank(json)) {
            return null;
        }

        try {
            return MAPPER.readValue(json, clazz);
        } catch (Exception ex) {
            // 只记录目标类型与异常类别，异常对象的消息或堆栈可能泄露原文
            log.error("JSON 反序列化失败: target={}, errorType={}", clazz.getSimpleName(), ex.getClass().getName());
            return null;
        }
    }

    /**
     * 创建空的可写 JSON 对象；相比解析 {@code {}}，本方法不经过字符串解析，适合从零组装字段
     *
     * @return {@link ObjectNode} 空的 {@link ObjectNode}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static ObjectNode newObjectNode() {
        return MAPPER.createObjectNode();
    }

    /**
     * 使用 Jackson 在内存中转换对象，不经过 JSON 字符串编解码
     * 适用于 {@link ObjectNode} 与强类型对象之间的转换
     *
     * @param fromValue 源对象
     * @param toType    目标类型
     * @param <T>       目标泛型
     * @return {@code T} 转换后的对象；源为 null 或转换失败返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static <T> T convertValue(Object fromValue, Class<T> toType) {
        if (fromValue == null) {
            return null;
        }

        try {
            return MAPPER.convertValue(fromValue, toType);
        } catch (Exception ex) {
            log.error("JSON 对象转换失败: target={}", toType.getSimpleName(), ex);
            return null;
        }
    }

    /**
     * 将 JSON 字符串解析为可写 {@link ObjectNode}
     *
     * @param json JSON 字符串
     * @return {@link ObjectNode} JSON 对象；空串或解析失败返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static ObjectNode toObjectNode(String json) {
        return fromJson(json, ObjectNode.class);
    }

    /**
     * 将扁平 JSON 对象解析为字符串键值，保持原有键顺序；值为 null 的键不保留，非字符串值按文本读取
     *
     * @param json JSON 对象字符串，可为空
     * @return {@link Map} 不可修改的键值；空串、解析失败或不是对象时为空映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static Map<String, String> toStringMap(String json) {
        ObjectNode node = toObjectNode(json);
        if (node == null) {
            return Map.of();
        }

        Map<String, String> values = new LinkedHashMap<>();
        for (Map.Entry<String, JsonNode> entry : node.properties()) {
            if (!entry.getValue().isNull()) {
                values.put(entry.getKey(), entry.getValue().asString());
            }
        }

        return Collections.unmodifiableMap(values);
    }

    /**
     * 将 JSON 对象解析为保持键顺序的可修改映射，值按 Jackson 默认类型读取
     *
     * @param json JSON 对象字符串，可为空
     * @return {@link Map} 可修改的映射；空串、解析失败或不是对象时为空映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static Map<String, Object> toObjectMap(String json) {
        ObjectNode node = toObjectNode(json);
        if (node == null) {
            return new LinkedHashMap<>();
        }
        return MAPPER.convertValue(node, MAP_TYPE);
    }

    /**
     * 读取可修改的 JSON 对象，嵌套对象和数组中的小数也保留原始精度
     *
     * @param json JSON 对象文本，空白和 JSON null 按空映射处理
     * @return {@link Map} 按输入顺序排列的键值对
     * @throws JacksonException 输入格式有误或根节点不是对象时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static Map<String, Object> readMapWithExactDecimals(String json) {
        if (StringUtils.isBlank(json)) {
            return new LinkedHashMap<>();
        }
        Map<String, Object> values = EXACT_DECIMAL_MAP_READER.readValue(json);
        return Objects.requireNonNullElseGet(values, LinkedHashMap::new);
    }

    /**
     * 读取可以跳过的历史数据，小数保留原始精度，格式错误时记录告警并返回空映射
     *
     * @param json 已保存的 JSON 对象文本
     * @return {@link Map} 可修改的键值对
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static Map<String, Object> readMapWithExactDecimalsOrEmpty(String json) {
        try {
            return readMapWithExactDecimals(json);
        } catch (JacksonException ex) {
            log.warn("读取 JSON 对象失败: errorType={}", ex.getClass().getSimpleName());
            return new LinkedHashMap<>();
        }
    }

    /**
     * 按传入顺序合并多个 JSON 对象，后面的同名字段覆盖前面的字段
     * 参数按低优先级到高优先级排列；空白或解析失败的对象会被跳过
     *
     * @param layers 由低到高排列的 JSON 对象字符串层
     * @return {@link ObjectNode} 合并后的可写 {@link ObjectNode}；无有效层时返回空对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static ObjectNode mergeObjectNodes(String... layers) {
        ObjectNode merged = newObjectNode();
        if (layers == null) {
            return merged;
        }

        // 逐层覆盖，后层字段优先
        for (String layer : layers) {
            ObjectNode node = toObjectNode(layer);
            if (node != null) {
                merged.setAll(node);
            }
        }
        return merged;
    }

    /**
     * 将对象转换为 JSON 对象，转换失败时抛出可展示的业务异常
     * 供保存接口复用转换和异常处理逻辑
     *
     * @param value 待转换对象
     * @return {@link ObjectNode} JSON 对象，保证非 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static ObjectNode requireObjectNode(Object value) {
        ObjectNode node = convertValue(value, ObjectNode.class);
        if (node == null) {
            throw BizException.i18n("common.json.invalid-format");
        }
        return node;
    }

    /**
     * 将对象转换为 JSON 对象并去掉值为 null 的字段，供部分更新区分“没提交”和“提交了值”
     *
     * @param value 待转换对象
     * @return {@link ObjectNode} 只含非 null 字段的 JSON 对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static ObjectNode requirePresentFields(Object value) {
        ObjectNode node = requireObjectNode(value);
        ObjectNode present = node.objectNode();
        node.properties().forEach(entry -> {
            if (!entry.getValue().isNull()) {
                present.set(entry.getKey(), entry.getValue());
            }
        });
        return present;
    }

    /**
     * JSON 字符串反序列化为泛型集合
     *
     * @param json        JSON 字符串
     * @param elementType 集合元素类型
     * @param <T>         元素泛型
     * @return {@link List} 反序列化列表；失败返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static <T> List<T> fromJsonList(String json, Class<T> elementType) {
        if (StringUtils.isBlank(json)) {
            return List.of();
        }

        try {
            TypeFactory typeFactory = MAPPER.getTypeFactory();
            JavaType listType = typeFactory.constructCollectionType(List.class, elementType);
            return MAPPER.readValue(json, listType);
        } catch (Exception ex) {
            // 只记录元素类型与异常类别，避免异常对象泄露原文
            log.error("JSON List 反序列化失败: elementType={}, errorType={}", elementType.getSimpleName(), ex.getClass().getName());
            return List.of();
        }
    }

    /**
     * 严格解析 Long 数字数组，拒绝字符串、浮点数和超出 Long 范围的元素
     * 空数组与格式错误分别返回存在的空列表和空 Optional
     *
     * @param json JSON 数组文本
     * @return {@link Optional} 合法数组中的 ID；格式错误时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static Optional<List<Long>> parseLongArray(String json) {
        JsonNode node = fromJson(json, JsonNode.class);
        if (node == null || !node.isArray()) {
            return Optional.empty();
        }

        if (StreamSupport.stream(node.spliterator(), false)
            .anyMatch(element -> !element.isIntegralNumber() || !element.canConvertToLong())) {
            return Optional.empty();
        }

        return Optional.of(StreamSupport.stream(node.spliterator(), false)
            .map(JsonNode::longValue)
            .toList());
    }

    /**
     * 供 Jackson 字段注解使用，按精确小数读取请求中的动态对象
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static final class ExactDecimalMapDeserializer extends ValueDeserializer<Map<String, Object>> {

        @Override
        public Map<String, Object> deserialize(JsonParser parser, DeserializationContext context) {
            // 只读取当前字段，后续字段仍由外层对象处理
            return EXACT_DECIMAL_MAP_READER.without(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readValue(parser);
        }
    }

    /**
     * 供 Jackson 字段注解使用，将 BigDecimal 和 BigInteger 输出为文本，避免浏览器解析时丢失精度
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    public static final class BigNumberToString extends StdConverter<Object, Object> {

        @Override
        public Object convert(Object value) {
            return value instanceof BigDecimal || value instanceof BigInteger ? value.toString() : value;
        }
    }
}
