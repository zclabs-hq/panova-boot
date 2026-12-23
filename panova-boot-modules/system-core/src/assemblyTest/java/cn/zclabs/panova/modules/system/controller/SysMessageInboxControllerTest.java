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

import cn.zclabs.panova.modules.system.application.service.SysMessageDeliveryService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 站内实时提醒连接的响应头测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
class SysMessageInboxControllerTest {

    @Test
    void streamDisablesProxyBuffering() {
        SysMessageDeliveryService service = mock(SysMessageDeliveryService.class);
        SseEmitter emitter = new SseEmitter();
        when(service.createInboxStream()).thenReturn(emitter);
        var response = new MockHttpServletResponse();

        SseEmitter result = new SysMessageInboxController(service).stream(response);

        assertThat(result).isSameAs(emitter);
        assertThat(response.getHeader("X-Accel-Buffering")).isEqualTo("no");
    }
}
