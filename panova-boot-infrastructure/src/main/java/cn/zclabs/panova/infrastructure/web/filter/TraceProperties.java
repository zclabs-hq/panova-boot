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

package cn.zclabs.panova.infrastructure.web.filter;

import cn.zclabs.panova.common.constants.Chars;
import jakarta.validation.constraints.AssertTrue;
import lombok.Getter;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * 绑定入站追踪标识的信任配置，只决定是否采信上游 X-Trace-Id
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "panova.trace")
public class TraceProperties {

    /**
     * 是否采信入站 {@code X-Trace-Id}
     * 只影响 trace_id 取值，不影响鉴权、租户隔离或数据权限
     * 为 {@code true} 时必须同时配置 inbound-secret；本地开发由 application-local.yaml 覆盖为 {@code false}
     *
     * @since 1.0.0 - 2026-05-01
     */
    private boolean acceptInbound = true;

    /**
     * 与 Nginx 写入的 {@code X-Trace-Source} 头做常量时间比对的密钥
     * 由环境变量 {@code PANOVA_TRACE_INBOUND_SECRET} 注入，不写进仓库
     *
     * @since 1.0.0 - 2026-05-01
     */
    private String inboundSecret = Chars.EMPTY;

    /**
     * 由 Bean Validation 隐式调用
     * accept-inbound 为 true 时 inbound-secret 必须非空，失败即启动失败，不允许静默降级为自生成
     *
     * @return {@code boolean} 配置合法时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @SuppressWarnings("unused")
    @AssertTrue(message = "{common.validation.trace.inbound-secret.required}")
    public boolean isInboundSecretConfiguredWhenAccepting() {
        return !acceptInbound || StringUtils.isNotBlank(inboundSecret);
    }
}
