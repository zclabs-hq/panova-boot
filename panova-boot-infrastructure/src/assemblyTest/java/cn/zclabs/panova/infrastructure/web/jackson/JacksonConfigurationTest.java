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

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.infrastructure.sensitive.DefaultUnmaskAuthorizer;
import cn.zclabs.panova.infrastructure.sensitive.UnmaskAuthorizer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import tools.jackson.databind.DatabindException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.ser.std.NullSerializer;

import java.math.BigDecimal;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 时间点按当前用户时区输出带偏移的 ISO 8601，并保留小数精度
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class JacksonConfigurationTest {

    /**
     * 每个用例结束后清掉线程上的用户，避免时区串到别的测试
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @AfterEach
    void clearContext() {
        UserContextHolder.clear();
    }

    /**
     * 序列化每次读取当前用户时区；换用户后同一时间点的偏移跟着变，入参里的偏移能解析回原时间点
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @Test
    void instantUsesCurrentUserZoneAndKeepsFraction() {
        JsonMapper mapper = mapper();
        Instant instant = Instant.parse("2026-09-23T02:00:00.123456Z");
        UserContextHolder.set(context("Asia/Shanghai"));
        assertEquals("\"2026-09-23T10:00:00.123456+08:00\"", mapper.writeValueAsString(instant));
        UserContextHolder.set(context("America/New_York"));
        assertEquals("\"2026-09-22T22:00:00.123456-04:00\"", mapper.writeValueAsString(instant));
        assertEquals(instant, mapper.readValue("\"2026-09-23T10:00:00.123456+08:00\"", Instant.class));
    }

    /**
     * 没有时区的日期时间不能作为 Instant 入参
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @Test
    void datetimeWithoutOffsetIsRejected() {
        JsonMapper mapper = mapper();
        assertThrows(DatabindException.class, () -> mapper.readValue("\"2026-09-23T10:00:00\"", Instant.class));
    }

    /**
     * 表单清空日期时提交空字符串，按未填写处理，后续更新据此把日期清空
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @Test
    void emptyDateStringBecomesNull() {
        JsonMapper mapper = mapper();
        assertNull(mapper.readValue("{\"date\":\"\"}", DateHolder.class).date());
        assertEquals(LocalDate.of(2026, 10, 23), mapper.readValue("{\"date\":\"2026-10-23\"}", DateHolder.class).date());
    }

    /**
     * 显式标注 nullsUsing = NullSerializer 的数值属性在空值时保留 JSON null，未标注的数值仍转空串
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Test
    void explicitNullSerializerPreservesJsonNullOnNumericFields() {
        JsonMapper mapper = mapper();
        JsonNode json = mapper.readTree(mapper.writeValueAsString(new NumericNullHolder(null, null)));

        assertEquals(true, json.get("nullableAmount").isNull());
        assertEquals("", json.get("defaultAmount").asString());
    }

    /**
     * 测试空值数值序列化覆盖
     *
     * @param nullableAmount 保留 null 的数值
     * @param defaultAmount  走全局空值规则的数值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    private record NumericNullHolder(
        @JsonSerialize(nullsUsing = NullSerializer.class) BigDecimal nullableAmount,
        BigDecimal defaultAmount) {
    }

    /**
     * 只含一个日期字段的入参
     *
     * @param date 日期
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private record DateHolder(LocalDate date) {
    }

    /**
     * 按线上配置装一个只用于本测试的映射器
     *
     * @return {@link JsonMapper} 带时间点偏移格式的映射器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private static JsonMapper mapper() {
        @SuppressWarnings("unchecked")
        ObjectProvider<UnmaskAuthorizer> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable(org.mockito.ArgumentMatchers.any()))
            .thenReturn(new DefaultUnmaskAuthorizer());
        JsonMapper.Builder builder = JsonMapper.builder();
        new JacksonConfiguration().jsonMapperBuilderCustomizer(provider).customize(builder);
        return builder.build();
    }

    /**
     * 造一个只带时区的用户上下文，其余身份字段留空
     *
     * @param timeZone 这次序列化要使用的时区
     * @return {@link UserContext} 测试用户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private static UserContext context(String timeZone) {
        return new UserContext(1L, "a", "n", null, null, List.of(), List.of(), List.of(), null, null,
            List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), timeZone, null, null);
    }
}
