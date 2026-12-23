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

package cn.zclabs.panova.modules.system.controller;

import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.infrastructure.log.capture.ApiPayloadCapturer;
import cn.zclabs.panova.infrastructure.log.LogProperties;
import cn.zclabs.panova.infrastructure.sensitive.DefaultUnmaskAuthorizer;
import cn.zclabs.panova.infrastructure.sensitive.UnmaskAuthorizer;
import cn.zclabs.panova.infrastructure.web.jackson.JacksonConfiguration;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileUploadPrepareVO;
import cn.zclabs.panova.modules.system.api.enums.FileUploadMode;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.beans.factory.ObjectProvider;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 准备上传接口的响应写入接口日志时，预签名地址被遮罩，其余字段保留
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-09
 */
class SysFileUploadPrepareLogTest {

    @Test
    void presignedUploadUrlsAreMaskedInApiLogs() {
        @SuppressWarnings("unchecked")
        ObjectProvider<UnmaskAuthorizer> authorizer = mock(ObjectProvider.class);
        when(authorizer.getIfAvailable(ArgumentMatchers.<Supplier<UnmaskAuthorizer>>any())).thenReturn(new DefaultUnmaskAuthorizer());
        JsonMapper.Builder builder = JsonMapper.builder();
        new JacksonConfiguration().jsonMapperBuilderCustomizer(authorizer).customize(builder);
        var capturer = new ApiPayloadCapturer(new LogProperties(), builder.build());
        var response = R.ok(SysFileUploadPrepareVO.builder()
            .taskId(5L)
            .mode(FileUploadMode.PRESIGNED_PUT)
            .expiresAt(Instant.parse("2026-10-28T09:00:00Z"))
            .files(List.of(new SysFileUploadPrepareVO.Item(0, "https://files.example.test/bucket/tenant/1/a.pdf"
                + "?X-Amz-Expires=3600&X-Amz-SignedHeaders=content-length%3Bhost&X-Amz-Signature=deadbeef",
                Map.of("if-none-match", "*"), null)))
            .build());

        String captured = capturer.captureResponseObject(response, "application/json").text();

        assertThat(captured).doesNotContain("deadbeef", "files.example.test", "X-Amz-Signature")
            .contains("PRESIGNED_PUT", "if-none-match");
    }
}
