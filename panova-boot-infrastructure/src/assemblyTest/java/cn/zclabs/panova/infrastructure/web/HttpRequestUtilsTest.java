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

package cn.zclabs.panova.infrastructure.web;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.DelegatingServletInputStream;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.ByteArrayInputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 读取当前 Servlet 请求，以及没有请求时 IpUtils 回退值的测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class HttpRequestUtilsTest {

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void returnsNullWithoutRequestContext() {
        assertThat(HttpRequestUtils.currentRequest()).isNull();
        assertThat(IpUtils.getClientIp()).isNull();
        assertThat(IpUtils.getUserAgent()).isNull();
    }

    @Test
    void blankAddressAndUserAgentBecomeNull() {
        var request = new MockHttpServletRequest();
        request.setRemoteAddr(" ");
        request.addHeader("User-Agent", " ");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        assertThat(IpUtils.getClientIp()).isNull();
        assertThat(IpUtils.getUserAgent()).isNull();
    }

    @Test
    void returnsBoundServletRequest() {
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1:8080");
        request.addHeader("User-Agent", "JUnit");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        assertThat(HttpRequestUtils.currentRequest()).isSameAs(request);
        assertThat(IpUtils.getClientIp()).isEqualTo("10.0.0.1");
        assertThat(IpUtils.getUserAgent()).isEqualTo("JUnit");
    }

    @Test
    void ignoresNonServletRequestAttributes() {
        RequestContextHolder.setRequestAttributes(mock(RequestAttributes.class));

        assertThat(HttpRequestUtils.currentRequest()).isNull();
        assertThat(IpUtils.getClientIp()).isNull();
        assertThat(IpUtils.getUserAgent()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"application/json", "application/json;charset=UTF-8", "APPLICATION/JSON; charset=utf-8"})
    void acceptsJsonWithUtf8(String contentType) {
        assertThat(HttpRequestUtils.isJsonUtf8(contentType)).isTrue();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "text/plain", "application/problem+json", "application/json;charset=ISO-8859-1",
        "application/json;charset=unknown-charset", "invalid"})
    void rejectsOtherMediaTypesAndCharsets(String contentType) {
        assertThat(HttpRequestUtils.isJsonUtf8(contentType)).isFalse();
    }

    @Test
    void acceptsBodyExactlyAtLimit() throws IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContent(new byte[] {1, 2, 3});
        assertThat(HttpRequestUtils.readBody(request, 3)).containsExactly(1, 2, 3);
    }

    @Test
    void rejectsDeclaredOversizeWithoutReadingStream() throws IOException {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getContentLengthLong()).thenReturn(4L);
        assertThatThrownBy(() -> HttpRequestUtils.readBody(request, 3))
            .isInstanceOf(HttpRequestUtils.BodyTooLargeException.class);
        verify(request, never()).getInputStream();
    }

    @Test
    void limitsUnknownLengthBodyToOneByteBeyondMaximum() throws IOException {
        HttpServletRequest request = mock(HttpServletRequest.class);
        ByteArrayInputStream source = new ByteArrayInputStream(new byte[10]);
        when(request.getContentLengthLong()).thenReturn(-1L);
        when(request.getInputStream()).thenReturn(new DelegatingServletInputStream(source));
        assertThatThrownBy(() -> HttpRequestUtils.readBody(request, 3))
            .isInstanceOf(HttpRequestUtils.BodyTooLargeException.class);
        assertThat(source.available()).isEqualTo(6);
    }
}
