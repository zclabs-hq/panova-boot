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

package cn.zclabs.panova.infrastructure.job.protocol;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * 执行器与调度中心协议通信专用的 JSON 编解码器
 * <p>
 * 独立于 Web 全局 Jackson 定制配置（不将 Long 转为字符串、不改写 null 值），
 * 并关闭基本类型空值失败与未知属性失败限制，兼容调度端 Gson 省略空字段或默认数值的 JSON 载荷
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@Slf4j
public final class JobProtocolCodec {

    /**
     * 协议专用映射器，允许基本类型缺省按零值接收且忽略额外字段
     */
    private static final JsonMapper PROTOCOL_MAPPER = JsonMapper.builder()
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
        .build();

    private JobProtocolCodec() {
    }

    /**
     * 序列化协议对象为 JSON 文本
     *
     * @param value 待序列化对象
     * @return {@link String} JSON 文本；对象为空或序列化失败时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return PROTOCOL_MAPPER.writeValueAsString(value);
        } catch (Exception ex) {
            log.error("调度协议 JSON 序列化失败: type={}", value.getClass().getSimpleName(), ex);
            return null;
        }
    }

    /**
     * 序列化协议对象为 JSON 文本，序列化失败时返回默认文本
     *
     * @param value        待序列化对象
     * @param defaultValue 序列化失败时返回的默认 JSON 文本
     * @return {@link String} JSON 文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static String toJson(Object value, String defaultValue) {
        return ObjectUtils.getIfNull(toJson(value), defaultValue);
    }

    /**
     * 反序列化协议 JSON 文本为指定类型
     *
     * @param json JSON 文本
     * @param type 目标类型
     * @param <T>  目标泛型
     * @return {@code T} 绑定结果；输入为空或解析失败时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static <T> T fromJson(String json, Class<T> type) {
        if (StringUtils.isBlank(json)) {
            return null;
        }
        try {
            return PROTOCOL_MAPPER.readValue(json, type);
        } catch (Exception ex) {
            log.warn("调度协议 JSON 反序列化失败: target={}, errorType={}", type.getSimpleName(), ex.getClass().getName());
            return null;
        }
    }
}
