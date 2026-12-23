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

import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * JsonUtils 解析失败的返回值与日志保护，异常对象不得泄露原文
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class JsonUtilsTest {

    @Test
    void toJsonWithDefaultSerializesValues() {
        assertEquals("{\"key\":\"value\"}", JsonUtils.toJson(Map.of("key", "value"), "{}"));
        assertEquals("{}", JsonUtils.toJson(Map.of(), "{}"));
    }

    @Test
    void toJsonWithDefaultHandlesNullWithoutChangingOriginalOverload() {
        assertNull(JsonUtils.toJson(null));
        assertEquals("{}", JsonUtils.toJson(null, "{}"));
        assertEquals("[]", JsonUtils.toJson(null, "[]"));
    }

    @Test
    void toJsonWithDefaultHandlesSerializationFailure() {
        FailingJsonValue value = new FailingJsonValue();
        assertNull(JsonUtils.toJson(value));
        assertEquals("{}", JsonUtils.toJson(value, "{}"));
    }

    @Test
    void fromJsonFailureReturnsNull() {
        assertNull(JsonUtils.fromJson("{not-json", JsonNode.class));
        assertNull(JsonUtils.fromJson("{not-json", Map.class));
    }

    @Test
    void fromJsonListFailureReturnsEmptyList() {
        List<Long> ids = JsonUtils.fromJsonList("{not-json", Long.class);
        assertTrue(ids.isEmpty());
        List<Long> wrongType = JsonUtils.fromJsonList("[{\"a\":1}]", Long.class);
        assertTrue(wrongType.isEmpty());
    }

    @Test
    void parseLongArrayKeepsEmptyDistinctFromMalformedAndRejectsCoercion() {
        assertEquals(List.of(1L, 2L), JsonUtils.parseLongArray("[1,2]").orElseThrow());
        assertEquals(List.of(), JsonUtils.parseLongArray("[]").orElseThrow());
        assertTrue(JsonUtils.parseLongArray("[\"1\"]").isEmpty());
        assertTrue(JsonUtils.parseLongArray("[1.5]").isEmpty());
        assertTrue(JsonUtils.parseLongArray("[9223372036854775808]").isEmpty());
        assertTrue(JsonUtils.parseLongArray("{bad").isEmpty());
    }

    @Test
    void toStringMapKeepsKeyOrderAndSkipsNullValues() {
        Map<String, String> values = JsonUtils.toStringMap("{\"b\":\"2\",\"a\":1,\"c\":null}");

        assertEquals(List.of("b", "a"), List.copyOf(values.keySet()));
        assertEquals("1", values.get("a"));
        assertEquals(Map.of(), JsonUtils.toStringMap(null));
        assertEquals(Map.of(), JsonUtils.toStringMap("[1]"));
        assertEquals(Map.of(), JsonUtils.toStringMap("{bad"));
    }

    @Test
    void toObjectMapKeepsKeyOrderAndNullValuesAndIsModifiable() {
        Map<String, Object> values = JsonUtils.toObjectMap("{\"b\":\"2\",\"a\":1,\"c\":null}");

        assertEquals(List.of("b", "a", "c"), List.copyOf(values.keySet()));
        assertEquals(1, values.get("a"));
        assertNull(values.get("c"));
        values.put("d", true);
        assertEquals(Map.of(), JsonUtils.toObjectMap(null));
        assertEquals(Map.of(), JsonUtils.toObjectMap("[1]"));
        assertEquals(Map.of(), JsonUtils.toObjectMap("{bad"));
        JsonUtils.toObjectMap(" ").put("e", 1);
    }

    @Test
    void readsExactDecimalsInNestedValuesAndKeepsOtherJsonTypes() {
        Map<String, Object> values = JsonUtils.readMapWithExactDecimals("""
            {"items":[{"rate":0.12345678901234567800},true,"1.20"],"quantity":9223372036854775808,"count":3}
            """);
        assertEquals(List.of("items", "quantity", "count"), List.copyOf(values.keySet()));
        assertEquals(List.of(Map.of("rate", new BigDecimal("0.12345678901234567800")), true, "1.20"), values.get("items"));
        assertEquals(new BigInteger("9223372036854775808"), values.get("quantity"));
        assertEquals(3, values.get("count"));
        assertEquals(0.5d, JsonUtils.toObjectMap("{\"rate\":0.5}").get("rate"));
    }

    @Test
    void malformedStoredMapsCanBeSkippedWhileUpdatesFailOnInvalidJson() {
        for (String json : List.of("{bad", "[]", "{} {}")) {
            assertThrows(JacksonException.class, () -> JsonUtils.readMapWithExactDecimals(json));
            Map<String, Object> empty = JsonUtils.readMapWithExactDecimalsOrEmpty(json);
            assertTrue(empty.isEmpty());
            empty.put("newField", 1);
        }
        assertTrue(JsonUtils.readMapWithExactDecimals(null).isEmpty());
        assertTrue(JsonUtils.readMapWithExactDecimals(" ").isEmpty());
        assertTrue(JsonUtils.readMapWithExactDecimals("null").isEmpty());
    }

    /**
     * 通过 getter 异常触发真实 Jackson 序列化失败
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private static final class FailingJsonValue {

        /**
         * 始终失败，用于验证工具类返回默认值的行为
         *
         * @return {@link String} 不会返回
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-11
         */
        @SuppressWarnings("unused")
        public String getValue() {
            throw new IllegalStateException("JSON test failure");
        }
    }
}
