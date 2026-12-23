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

package cn.zclabs.panova.plugins.log.storage.postgres.persistence.assembler;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.enums.LogSource;
import cn.zclabs.panova.common.enums.OperationType;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.plugins.log.storage.api.dto.*;
import cn.zclabs.panova.plugins.log.storage.api.enums.*;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证采集快照、四类专属字段和 JSON/IP 空值规则在转换后保持一致
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-17
 */
class PostgresLogAssemblersTest {

    @Test
    void mapsAllOperationFields() {
        LogHeaderDTO header = header("192.0.2.9");
        OperationLogEventDTO event = new OperationLogEventDTO(header, "42", "SO-42", OperationType.FILE_UPLOAD,
            "上传附件", "审核意见", Map.of("files", List.of(Map.of("id", "9", "name", "合同.pdf"))), null,
            Map.of("amount", 99));
        LogOperationDO actual = PostgresLogOperationAssembler.INSTANCE.toOperationDO(event);
        assertHeader(actual, header);
        assertThat(actual).extracting("bizId", "bizNo", "operationType", "content", "reason", "extra", "apiLogId",
                "context")
            .containsExactly("42", "SO-42", "FILE_UPLOAD", "上传附件", "审核意见", JsonUtils.toJson(event.extra()),
                null, JsonUtils.toJson(event.context()));
        var stored = PostgresLogOperationAssembler.INSTANCE.toOperationRecord(actual);
        assertThat(stored.operationType()).isEqualTo(OperationType.FILE_UPLOAD);
        assertThat(stored.extra()).isEqualTo(JsonUtils.toJson(event.extra()));
    }

    @Test
    void mapsAllApiFieldsIncludingSeparateStartTime() {
        LogHeaderDTO header = header("2001:db8::1");
        ApiLogEventDTO event = new ApiLogEventDTO(header, "提交订单", List.of("sls:order:create"), LogApiDirection.OUTBOUND,
            header.occurredAt().minusSeconds(2), "POST", "/api/orders", "/api/orders/{id}", "peer.example", 201, "OK",
            LogResult.SUCCESS, 2000, Map.of("accept", List.of("application/json")), Map.of("page", List.of("2")),
            "request-body", Map.of("content-type", List.of("application/json")), "response-body",
            Map.of("truncated", false), Map.of());
        LogApiDO actual = PostgresLogApiAssembler.INSTANCE.toApiDO(event);
        assertThat(actual.getActionName()).isEqualTo("提交订单");
        assertThat(PostgresLogApiAssembler.INSTANCE.toApiRecord(actual).permissionCodes()).containsExactly("sls:order:create");
        assertHeader(actual, header);
        assertThat(actual).extracting("clientIp", "clientRegion").containsExactly(header.clientIp(),
            header.clientRegion());
        assertThat(actual).extracting("direction", "startedAt", "method", "path", "route", "peer", "httpStatus",
                "bizCode", "result", "durationMs", "requestHeaders", "queryParams", "requestBody", "responseHeaders",
                "responseBody", "capture")
            .containsExactly("OUTBOUND", event.startedAt(), "POST", "/api/orders", "/api/orders/{id}", "peer.example",
                201, "OK", "SUCCESS", 2000, JsonUtils.toJson(event.requestHeaders()),
                JsonUtils.toJson(event.queryParams()), "request-body", JsonUtils.toJson(event.responseHeaders()),
                "response-body", JsonUtils.toJson(event.capture()));
    }

    @Test
    void mapsAllExceptionFieldsAndPreservesMessagePlaceholder() {
        LogHeaderDTO header = header("192.0.2.10");
        ExceptionLogEventDTO event = new ExceptionLogEventDTO(header, "sys", LogExceptionType.BUG, "E-2", "OuterException",
            "RootException", Chars.PLACEHOLDER, "stack", "fingerprint", Map.of("retry", true));
        LogExceptionDO actual = PostgresLogExceptionAssembler.INSTANCE.toExceptionDO(event);
        assertHeader(actual, header);
        assertThat(actual).extracting("clientIp", "clientRegion").containsExactly(header.clientIp(),
            header.clientRegion());
        assertThat(actual).extracting("module", "exceptionType", "errorCode", "exceptionClass", "rootClass", "message",
                "stackTrace", "fingerprint", "context")
            .containsExactly("sys", "BUG", "E-2", "OuterException", "RootException", Chars.PLACEHOLDER, "stack",
                "fingerprint", JsonUtils.toJson(event.context()));
    }

    @Test
    void mapsAllLoginFieldsIncludingImpersonation() {
        LogHeaderDTO header = header("192.0.2.11");
        LoginLogEventDTO event = new LoginLogEventDTO(header, 201L, 301L, "account", LogLoginAction.IMPERSONATE_START,
            LogResult.SUCCESS, "E-3", "agent", "WEB", 401L, Map.of("target", "test"));
        LogLoginDO actual = PostgresLogLoginAssembler.INSTANCE.toLoginDO(event);
        assertHeader(actual, header);
        assertThat(actual).extracting("clientIp", "clientRegion").containsExactly(header.clientIp(),
            header.clientRegion());
        assertThat(actual).extracting("sessionId", "userId", "account", "action", "result", "errorCode", "userAgent",
                "loginDevice", "impersonationSessionId", "context")
            .containsExactly(201L, 301L, "account", "IMPERSONATE_START", "SUCCESS", "E-3", "agent", "WEB", 401L,
                JsonUtils.toJson(event.context()));
    }

    @Test
    void missingIpAndJsonKeepTheirOriginalSemantics() {
        LogHeaderDTO header = new LogHeaderDTO(UuidUtils.generateV7(), Instant.now(), Instant.now(), null, null, null, null,
            LogSource.SYSTEM, null, null);
        LoginLogEventDTO event = new LoginLogEventDTO(header, null, null, "account", LogLoginAction.LOGIN, LogResult.FAILURE,
            null, null, null, null, null);
        LogLoginDO actual = PostgresLogLoginAssembler.INSTANCE.toLoginDO(event);
        assertThat(actual.getTenantId()).isNull();
        assertThat(actual.getActorId()).isNull();
        assertThat(actual.getClientIp()).isNull();
        assertThat(actual.getContext()).isEqualTo("{}");
    }

    @Test
    void absentOperationJsonFieldsBecomeEmptyObjects() {
        OperationLogEventDTO event = new OperationLogEventDTO(header(null), null, null, OperationType.CREATE, "创建", null,
            null, null, null);
        assertThat(PostgresLogOperationAssembler.INSTANCE.toOperationDO(event)).extracting("extra", "context")
            .containsExactly("{}", "{}");
    }

    @Test
    void allAbsentApiJsonFieldsBecomeEmptyObjects() {
        ApiLogEventDTO event = new ApiLogEventDTO(header(null), null, List.of(), LogApiDirection.INBOUND, Instant.now(), "GET",
            "/health", null, null, null, null, LogResult.SUCCESS, null, null, null, null, null, null, null, Map.of());
        assertThat(PostgresLogApiAssembler.INSTANCE.toApiDO(event))
            .extracting("requestHeaders", "queryParams", "responseHeaders", "capture")
            .containsExactly("{}", "{}", "{}", "{}");
    }

    @ParameterizedTest
    @ValueSource(strings = {"invalid-ip", "192.0.2.9", "2001:db8::1", "UNKNOWN", " unknown ", " 192.0.2.9 "})
    void presentIpIsPreservedForDatabaseValidation(String ip) {
        LogHeaderDTO header = new LogHeaderDTO(UuidUtils.generateV7(), Instant.now(), Instant.now(), null, null, null, null,
            LogSource.SYSTEM, ip, null);
        LoginLogEventDTO event = new LoginLogEventDTO(header, null, null, "account", LogLoginAction.LOGIN, LogResult.FAILURE,
            null, null, null, null, null);
        assertThat(PostgresLogLoginAssembler.INSTANCE.toLoginDO(event).getClientIp()).isEqualTo(ip);
    }

    /**
     * 构造与写入线程无关的采集快照
     *
     * @param ip 客户端 IP
     * @return {@link LogHeaderDTO} 采集快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private static LogHeaderDTO header(String ip) {
        return new LogHeaderDTO(UuidUtils.generateV7(), Instant.parse("2026-09-18T10:11:12.123456Z"),
            Instant.parse("2026-09-18T10:11:13.654321Z"), "trace-42", 101L, 102L, "operator", LogSource.WEB, ip,
            "region");
    }

    /**
     * 四类日志都必须完整保留公共字段，且不能用写入时的上下文重新填充
     *
     * @param actual 持久化对象
     * @param header 采集快照
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private static void assertHeader(LogRecordDO actual, LogHeaderDTO header) {
        assertThat(actual).extracting("id", "occurredAt", "recordedAt", "traceId", "tenantId", "actorId",
                "actorName", "source")
            .containsExactly(header.id(), header.occurredAt(), header.recordedAt(), header.traceId(), header.tenantId(),
                header.actorId(), header.actorName(), "WEB");
    }
}
