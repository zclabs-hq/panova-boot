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

package cn.zclabs.panova.modules.system.infrastructure.template;

import com.sun.net.httpserver.HttpServer;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.api.enums.WatermarkLayout;
import cn.zclabs.panova.modules.system.api.exports.dto.WatermarkDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 验证 {@link GotenbergClient} 的 PDF 水印布局、角度校验和加密流程
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
class GotenbergClientWatermarkTest {

    /**
     * 解析 multipart 表单内的 stages JSON 字段
     */
    private static final Pattern STAGES_PATTERN = Pattern.compile("name=\"stages\"[\\s\\S]*?\\r\\n\\r\\n(\\[[\\s\\S]*?\\])\\r\\n");

    /**
     * 解析 multipart 表单内的单值字段
     */
    private static final Pattern FIELD_PATTERN = Pattern.compile("name=\"([^\"]+)\"[\\s\\S]*?\\r\\n\\r\\n([^\\r\\n]*)");

    /** JSON 解析器 */
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    /** 本地模拟 HTTP 服务端 */
    private HttpServer server;

    /** 被测 Gotenberg 客户端 */
    private GotenbergClient client;

    /** 捕获到的请求记录列表 */
    private List<RecordedRequest> requests;

    @BeforeEach
    void startServer() throws IOException {
        requests = new ArrayList<>();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            byte[] body = exchange.getRequestBody().readAllBytes();
            requests.add(new RecordedRequest(
                exchange.getRequestURI().getPath(),
                new String(body, StandardCharsets.UTF_8)));
            byte[] response = "%PDF-1.4\nstamped".getBytes(StandardCharsets.ISO_8859_1);
            exchange.getResponseHeaders().add("Content-Type", "application/pdf");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        client = new GotenbergClient("http://127.0.0.1:" + server.getAddress().getPort(), Duration.ofSeconds(5));
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void centerWatermarkPostsStampTextForAllowedAnglesAndEncryptsAfterward() {
        byte[] rawPdf = "%PDF-1.4\nraw".getBytes(StandardCharsets.ISO_8859_1);
        for (int angle : List.of(0, 30, 45)) {
            requests.clear();
            WatermarkDTO watermark = WatermarkDTO.builder()
                .text("CONFIDENTIAL")
                .layout(WatermarkLayout.CENTER)
                .angle(angle)
                .build();

            byte[] result = client.protect(rawPdf, watermark, "secret");

            assertThat(new String(result, StandardCharsets.ISO_8859_1)).startsWith("%PDF-");
            assertThat(requests).extracting(RecordedRequest::path)
                .containsExactly("/forms/pdf/stamp-text", "/forms/pdf/encrypt");
            String stampBody = requests.getFirst().body();
            assertThat(stampBody).contains("CONFIDENTIAL");
            assertThat(extractField(stampBody, "position")).isEqualTo("center");
            assertThat(extractField(stampBody, "rotation")).isEqualTo(Integer.toString(angle));
            assertThat(requests.get(1).body()).contains("userPassword").contains("secret");
        }
    }

    @Test
    void tileWatermarkDefaultsLayoutAndAngleAndBuildsPipeStages() throws Exception {
        byte[] rawPdf = "%PDF-1.4\nraw".getBytes(StandardCharsets.ISO_8859_1);
        WatermarkDTO watermark = WatermarkDTO.builder().text("INTERNAL").build();

        client.protect(rawPdf, watermark, null);

        assertThat(requests).hasSize(1);
        assertThat(requests.getFirst().path()).isEqualTo("/forms/pdf/pipe");
        Matcher matcher = STAGES_PATTERN.matcher(requests.getFirst().body());
        assertThat(matcher.find()).isTrue();
        JsonNode stages = MAPPER.readTree(matcher.group(1));
        assertThat(stages).hasSize(9);
        assertThat(stages.get(0).get("op").asString()).isEqualTo("stamp-text");
        assertThat(stages.get(0).get("text").asString()).isEqualTo("INTERNAL");
        assertThat(stages.get(0).get("rotation").asInt()).isEqualTo(30);
    }

    @Test
    void blankWatermarkSkipsStampingAndUnsupportedAngleIsRejected() {
        byte[] rawPdf = "%PDF-1.4\nraw".getBytes(StandardCharsets.ISO_8859_1);

        assertThat(client.protect(rawPdf, WatermarkDTO.builder().text("   ").build(), null)).isEqualTo(rawPdf);
        assertThat(requests).isEmpty();

        assertThatThrownBy(() -> client.protect(rawPdf,
            WatermarkDTO.builder().text("DRAFT").layout(WatermarkLayout.CENTER).angle(15).build(), null))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("export.watermark.angle.invalid"));
        assertThat(requests).isEmpty();
    }

    /**
     * 提取 multipart 表单中的文本字段值
     *
     * @param body      请求体文本
     * @param fieldName 字段名
     * @return {@link String} 字段取值，未命中时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static String extractField(String body, String fieldName) {
        Matcher matcher = FIELD_PATTERN.matcher(body);
        while (matcher.find()) {
            if (fieldName.equals(matcher.group(1))) {
                return matcher.group(2);
            }
        }
        return null;
    }

    /**
     * 捕获的本地模拟请求快照
     *
     * @param path 请求路径
     * @param body 请求正文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record RecordedRequest(String path, String body) {
    }
}
