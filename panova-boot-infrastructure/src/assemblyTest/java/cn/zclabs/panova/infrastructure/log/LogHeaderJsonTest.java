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

package cn.zclabs.panova.infrastructure.log;

import cn.zclabs.panova.common.enums.OperationType;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.plugins.log.storage.api.dto.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 四类日志的 JSON 使用 header 字段，并能完整还原日志事件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class LogHeaderJsonTest {

    @ParameterizedTest
    @MethodSource("events")
    void headerUsesItsJavaNameAndRoundTrips(LogEventDTO event) {
        String json = JsonUtils.toJson(Map.of("type", event.type().name(), "event", event));
        assertThat(json).isNotNull();

        JsonMapper mapper = JsonMapper.builder().build();
        JsonNode payload = mapper.readTree(json).path("event");
        assertThat(payload.has("envelope")).isFalse();
        assertThat(payload.path("header").path("traceId").asString()).isEqualTo("trace-id");
        assertThat(mapper.readValue(payload.toString(), event.getClass())).isEqualTo(event);
    }

    static Stream<LogEventDTO> events() {
        Instant now = Instant.parse("2026-09-16T00:00:00Z");
        LogHeaderDTO header = new LogHeaderDTO(UUID.fromString("00000000-0000-0000-0000-000000000001"), now, now,
            "trace-id", null, null, null, null, null, null);
        return Stream.of(
            new OperationLogEventDTO(header, null, null, OperationType.CREATE, null, null, null, null, null),
            new ApiLogEventDTO(header, null, List.of(), null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, Map.of()),
            new ExceptionLogEventDTO(header, null, null, null, null, null, null, null, null, null),
            new LoginLogEventDTO(header, null, null, null, null, null, null, null, null, null, null));
    }
}
