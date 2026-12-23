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

package cn.zclabs.panova.infrastructure.log.capture;

import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.infrastructure.sensitive.RoleBasedUnmaskAuthorizer;
import cn.zclabs.panova.infrastructure.sensitive.Sensitive;
import cn.zclabs.panova.infrastructure.sensitive.SensitiveType;
import cn.zclabs.panova.infrastructure.sensitive.UnmaskAuthorizer;
import cn.zclabs.panova.infrastructure.log.LogProperties;
import cn.zclabs.panova.infrastructure.security.SecurityProperties;
import cn.zclabs.panova.infrastructure.web.TraceHeaders;
import cn.zclabs.panova.infrastructure.sensitive.DefaultUnmaskAuthorizer;
import cn.zclabs.panova.infrastructure.web.jackson.JacksonConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 校验对象字段脱敏、请求头的采集范围和查询参数遮罩
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
class ApiPayloadCapturerTest {

    /**
     * 对象正文按 JSON 请求采集
     */
    private static final String JSON = "application/json";

    /**
     * 使用测试配置创建的正文处理器，验证遮罩与截断
     */
    private final ApiPayloadCapturer capturer = new ApiPayloadCapturer(new LogProperties(), springLikeMapper());

    @Test
    void presignedLinksAreRedactedWithoutChangingOrdinaryUrls() {
        String captured = capturer.captureRequestObject(Map.of("url",
            "https://files.example.test/private/key?X-Amz-Expires=3600&X-Amz-Signature=test-signature"), JSON).text();
        assertFalse(captured.contains("files.example.test"));
        assertFalse(captured.contains("test-signature"));
        String ordinary = capturer.captureRequestObject(Map.of("url", "https://example.test/help"), JSON).text();
        assertTrue(ordinary.contains("https://example.test/help"));
    }

    @Test
    void jobManagementBodiesDoNotExposeTaskParametersOrCode() {
        Map<String, Object> body = Map.of("jobInfo", Map.of("executorParam", "private-param",
            "glueSource", "private-script"), "logContent", "private-log",
            "triggerMsg", "private-trigger", "handleMsg", "private-handle");
        String captured = capturer.captureRequestObject(body, JSON).text();
        assertFalse(captured.contains("private-param"));
        assertFalse(captured.contains("private-script"));
        assertFalse(captured.contains("private-log"));
        assertFalse(captured.contains("private-trigger"));
        assertFalse(captured.contains("private-handle"));
    }

    @Test
    void sanitizeRedactsSensitiveKeys() {
        Map<String, Object> nested = new LinkedHashMap<>();
        nested.put("password", "p@ss-secret-1");
        nested.put("token", "tok-value-2");
        nested.put("authorization", "Bearer leak");
        nested.put("api_key", "key-1");
        nested.put("apikey", "key-2");
        nested.put("credential", "cred-3");
        nested.put("private_key", "priv-4");
        nested.put("access_key", "acc-5");
        nested.put("name", "zhang");
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("user", nested);
        root.put("roles", List.of(Map.of("secret", "hidden", "code", "ADMIN")));

        String text = capturer.captureRequestObject(root, JSON).text();
        for (String key : List.of("password", "token", "authorization", "api_key", "apikey", "credential",
            "private_key", "access_key", "secret")) {
            assertTrue(text.contains("\"%s\":\"***\"".formatted(key)), key);
        }
        assertTrue(text.contains("\"name\":\"zhang\""));
        assertTrue(text.contains("\"code\":\"ADMIN\""));
    }

    @Test
    void captureObjectAppliesSensitiveAndLongToString() {
        SensitiveUserView view = new SensitiveUserView();
        ApiPayloadCapturer.CapturedBody body = capturer.captureRequestObject(view, JSON);
        assertEquals("STORED", body.meta().get("status"));
        assertFalse(body.text().contains("13800138000"));
        assertFalse(body.text().contains("admin@example.com"));
        assertTrue(body.text().contains("138****8000"));
        assertTrue(body.text().contains("a***@example.com"));
        assertTrue(body.text().contains("\"id\":\"9007199254740993\""));
        assertTrue(body.text().contains("zhang"));
    }

    @Test
    void sanitizeKeepsSharedEmptyListsInsteadOfNull() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("left", List.of());
        root.put("right", List.of());

        assertEquals("{\"left\":[],\"right\":[]}", capturer.captureRequestObject(root, JSON).text());
    }

    @Test
    void captureObjectOmitsWhenNestingExceedsLimit() {
        Object nested = "leaf";
        for (int index = 0; index < ApiPayloadCapturer.MAX_NESTING_DEPTH + 4; index++) {
            nested = Map.of("n", nested);
        }
        ApiPayloadCapturer.CapturedBody body = capturer.captureRequestObject(nested, JSON);
        assertEquals("OMITTED", body.meta().get("status"));
        assertEquals("parse-failed", body.meta().get("reason"));
        assertNull(body.text());
    }

    @Test
    void captureObjectWritesFilenameAndOmitsBinaryLeaves() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("file", new MockMultipartFile("file", "photo.png", "image/png", new byte[]{1, 2, 3}));
        root.put("payload", new byte[]{1, 2, 3});
        root.put("secretChars", "hidden".toCharArray());
        root.put("name", "zhang");

        ApiPayloadCapturer.CapturedBody body = capturer.captureRequestObject(root, JSON);
        assertTrue(body.text().contains("photo.png"));
        assertTrue(body.text().contains("\"omitted\":\"binary\""));
        assertFalse(body.text().contains("hidden"));
        assertFalse(body.text().contains("AQID"));
        assertTrue(body.text().contains("zhang"));
    }

    @Test
    void captureObjectKeepsReplacementCharWhenTruncating() {
        String payload = "\uFFFD" + "a".repeat(80);
        LogProperties properties = new LogProperties();
        properties.getCapture().getApi().setRequestBodyMaxBytes(20);
        ApiPayloadCapturer.CapturedBody body = new ApiPayloadCapturer(properties, springLikeMapper())
            .captureRequestObject(payload, JSON);
        assertEquals("TRUNCATED", body.meta().get("status"));
        assertEquals("too-large", body.meta().get("reason"));
        assertTrue(body.text().contains("\uFFFD"));
    }

    @Test
    void captureJsonRedactsAndOmitsMalformed() {
        byte[] raw = "{\"password\":\"p@ss-secret-1\",\"name\":\"zhang\"}".getBytes(StandardCharsets.UTF_8);
        ApiPayloadCapturer.CapturedBody body = capturer.captureJson(raw, "application/json", 65536);
        assertFalse(body.text().contains("p@ss-secret-1"));
        assertTrue(body.text().contains("zhang"));
        assertEquals(true, body.meta().get("transformed"));

        ApiPayloadCapturer.CapturedBody broken = capturer.captureJson(
            "{\"password\":\"p@ss-secret-1\"".getBytes(StandardCharsets.UTF_8), "application/json", 65536);
        assertEquals("OMITTED", broken.meta().get("status"));
        assertEquals("parse-failed", broken.meta().get("reason"));
        assertNull(broken.text());
    }

    @Test
    void logCaptureKeepsMaskWhenPageUnmaskAllowed() {
        UserContextHolder.set(new UserContext(99L, "admin", "admin", null, null, List.of(),
            List.of("PLATFORM_ADMIN"), List.of(), null, null, List.of(), null, null, List.of(), List.of(),
            Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));
        try {
            SecurityProperties securityProperties = new SecurityProperties();
            RoleBasedUnmaskAuthorizer authorizer = new RoleBasedUnmaskAuthorizer(securityProperties);
            JsonMapper pageMapper = mapperWith(authorizer);
            SensitiveUserView view = new SensitiveUserView();
            String pageJson = pageMapper.writeValueAsString(view);
            assertTrue(pageJson.contains("13800138000"));
            assertTrue(pageJson.contains("admin@example.com"));

            ApiPayloadCapturer logCapturer = new ApiPayloadCapturer(new LogProperties(), pageMapper);
            ApiPayloadCapturer.CapturedBody body = logCapturer.captureRequestObject(view, "application/json");
            assertEquals("STORED", body.meta().get("status"));
            assertFalse(body.text().contains("13800138000"));
            assertFalse(body.text().contains("admin@example.com"));
            assertTrue(body.text().contains("138****8000"));
        } finally {
            UserContextHolder.clear();
        }
    }

    @Test
    void emptyBodyContentTypesSkipInboundAndOutbound() {
        LogProperties properties = new LogProperties();
        properties.getCapture().getApi().setBodyContentTypes(List.of());
        ApiPayloadCapturer restricted = new ApiPayloadCapturer(properties, springLikeMapper());
        SensitiveUserView view = new SensitiveUserView();
        ApiPayloadCapturer.CapturedBody inbound = restricted.captureRequestObject(view, "application/json");
        assertEquals("SKIPPED", inbound.meta().get("status"));
        assertEquals("content-type", inbound.meta().get("reason"));

        ApiPayloadCapturer.CapturedBody outbound = restricted.captureJson(
            "{\"name\":\"zhang\"}".getBytes(StandardCharsets.UTF_8), "application/json", 65536);
        assertEquals("SKIPPED", outbound.meta().get("status"));
    }

    @Test
    void whitelistAllowsVendorJsonAndIgnoresCharset() {
        LogProperties properties = new LogProperties();
        properties.getCapture().getApi().setBodyContentTypes(List.of("application/json"));
        ApiPayloadCapturer restricted = new ApiPayloadCapturer(properties, springLikeMapper());
        byte[] raw = "{\"name\":\"zhang\"}".getBytes(StandardCharsets.UTF_8);
        ApiPayloadCapturer.CapturedBody vendor = restricted.captureJson(
            raw, "application/vnd.api+json; charset=utf-8", 65536);
        assertEquals("STORED", vendor.meta().get("status"));
        assertTrue(vendor.text().contains("zhang"));

        ApiPayloadCapturer.CapturedBody xml = restricted.captureJson(
            "<name>zhang</name>".getBytes(StandardCharsets.UTF_8), "application/xml", 65536);
        assertEquals("SKIPPED", xml.meta().get("status"));

        ApiPayloadCapturer.CapturedBody inboundMissing = restricted.captureRequestObject(new SensitiveUserView(), null);
        assertEquals("STORED", inboundMissing.meta().get("status"));
        ApiPayloadCapturer.CapturedBody inboundXml = restricted.captureRequestObject(new SensitiveUserView(), "text/xml");
        assertEquals("SKIPPED", inboundXml.meta().get("status"));
    }

    @Test
    void enforceAllowedContentTypeRejectsStashedBody() {
        ApiPayloadCapturer.CapturedBody stored = capturer.captureRequestObject(new SensitiveUserView(), "application/json");
        assertEquals("STORED", stored.meta().get("status"));
        ApiPayloadCapturer.CapturedBody rejected = capturer.enforceAllowedContentType(stored, "image/png");
        assertEquals("SKIPPED", rejected.meta().get("status"));
        assertEquals("content-type", rejected.meta().get("reason"));
    }

    @Test
    void captureJsonSkipsNonJson() {
        ApiPayloadCapturer.CapturedBody xml = capturer.captureJson(
            "<user><password>p@ss</password></user>".getBytes(StandardCharsets.UTF_8), "application/xml", 65536);
        assertEquals("SKIPPED", xml.meta().get("status"));
        assertEquals("content-type", xml.meta().get("reason"));
        assertNull(xml.text());

        ApiPayloadCapturer.CapturedBody image = capturer.captureJson(new byte[]{1, 2, 3}, "image/png", 1024);
        assertEquals("SKIPPED", image.meta().get("status"));
    }

    @Test
    void captureJsonOmitsIncompletePrefix() {
        byte[] raw = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
        ApiPayloadCapturer.CapturedBody body = capturer.captureJson(raw, raw.length + 20, "application/json", 65536);
        assertEquals("OMITTED", body.meta().get("status"));
        assertEquals("incomplete", body.meta().get("reason"));
        assertNull(body.text());
    }

    @Test
    void headersKeepWhitelistAndDropTraceSource() {
        Map<String, List<String>> raw = Map.of(
            "Content-Type", List.of("application/json"),
            TraceHeaders.TRACE_SOURCE, List.of("secret"),
            "Cookie", List.of("a=1"));
        Map<String, List<String>> headers = capturer.headers(
            name -> enumerationOf(raw.getOrDefault(name, List.of())),
            raw.keySet());
        assertEquals(List.of("application/json"), headers.get("Content-Type"));
        assertFalse(headers.containsKey(TraceHeaders.TRACE_SOURCE));
        assertFalse(headers.containsKey("Cookie"));
    }

    @Test
    void responseHeadersKeepLocationAndDropUserAgent() {
        Map<String, List<String>> raw = Map.of(
            "Content-Type", List.of("application/json"),
            "Location", List.of("/next"),
            "Retry-After", List.of("5"),
            "User-Agent", List.of("probe"));
        Map<String, List<String>> headers = capturer.responseHeaders(
            name -> enumerationOf(raw.getOrDefault(name, List.of())),
            raw.keySet());
        assertEquals(List.of("application/json"), headers.get("Content-Type"));
        assertEquals(List.of("/next"), headers.get("Location"));
        assertEquals(List.of("5"), headers.get("Retry-After"));
        assertFalse(headers.containsKey("User-Agent"));
    }

    @Test
    void queryParamsFromRawQueryDoesNotNeedParameterMap() {
        Map<String, List<String>> params = capturer.queryParamsFromRawQuery("name=zhang&token=leak-1&api_key=leak-2");
        assertEquals(List.of("zhang"), params.get("name"));
        assertEquals(List.of("***"), params.get("token"));
        assertEquals(List.of("***"), params.get("api_key"));
    }

    private static Enumeration<String> enumerationOf(List<String> values) {
        return Collections.enumeration(values);
    }

    private static JsonMapper springLikeMapper() {
        return mapperWith(new DefaultUnmaskAuthorizer());
    }

    private static JsonMapper mapperWith(UnmaskAuthorizer authorizer) {
        @SuppressWarnings("unchecked")
        ObjectProvider<UnmaskAuthorizer> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable(org.mockito.ArgumentMatchers.<Supplier<UnmaskAuthorizer>>any()))
            .thenReturn(authorizer);
        JsonMapper.Builder builder = JsonMapper.builder();
        new JacksonConfiguration().jsonMapperBuilderCustomizer(provider).customize(builder);
        return builder.build();
    }

    /**
     * 带 {@code @Sensitive} 的视图，复现自行创建且未配置脱敏规则的 ObjectMapper 将个人敏感信息明文写入日志
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    static final class SensitiveUserView {

        /**
         * 用于验证普通字段采集行为的测试名称
         */
        public String name = "zhang";

        /**
         * 带脱敏注解的测试手机号
         */
        @Sensitive(type = SensitiveType.PHONE)
        public String phone = "13800138000";

        /**
         * 带脱敏注解的测试邮箱
         */
        @Sensitive(type = SensitiveType.EMAIL)
        public String email = "admin@example.com";

        /**
         * 超过 JavaScript 安全整数范围的测试主键，用于验证序列化结果
         */
        public Long id = 9007199254740993L;
    }
}
