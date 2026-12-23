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

package cn.zclabs.panova.infrastructure.job;

import cn.zclabs.panova.common.constants.Chars;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;

/**
 * 随主应用按需启用的任务执行器配置，包含开关、调度端连接、注册地址和日志设置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "panova.job.executor")
public class JobExecutorProperties {

    /**
     * 是否启用随主应用运行的任务执行器，默认关闭
     */
    private boolean enabled = false;

    /**
     * 调度端地址，包含实际访问路径前缀；多个地址用逗号分隔
     */
    private String adminAddresses = Chars.EMPTY;

    /**
     * 由 Bean Validation 隐式调用
     * 启用执行器时校验每个调度端地址，避免注册任务在无效地址上反复重试
     *
     * @return {@code true} 表示未启用执行器，或地址均为完整 HTTP(S) 地址
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @SuppressWarnings("unused")
    @AssertTrue(message = "panova.job.executor.admin-addresses 必须是完整的 HTTP(S) 地址")
    public boolean isAdminAddressesValid() {
        if (!enabled) {
            return true;
        }
        if (StringUtils.isBlank(adminAddresses)) {
            return false;
        }
        for (String address : adminAddresses.split(Chars.COMMA, -1)) {
            try {
                URI uri = URI.create(address.trim());
                if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
                    || uri.getHost() == null || uri.getRawUserInfo() != null
                    || uri.getRawQuery() != null || uri.getRawFragment() != null) {
                    return false;
                }
            } catch (IllegalArgumentException ex) {
                return false;
            }
        }
        return true;
    }

    /**
     * 执行器通信令牌，需与调度端该执行器分组配置的令牌一致
     */
    private String accessToken = Chars.EMPTY;

    /**
     * 由 Bean Validation 隐式调用
     * 启用执行器时校验通信令牌不能为空，关闭时不强制要求部署配置令牌
     *
     * @return {@code true} 表示未启用执行器，或令牌非空白
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-05
     */
    @SuppressWarnings("unused")
    @AssertTrue(message = "panova.job.executor.access-token 不能为空")
    public boolean isAccessTokenValid() {
        return !enabled || StringUtils.isNotBlank(accessToken);
    }

    /**
     * 执行器请求调度端的超时时间，单位为秒
     */
    @Min(1)
    @Max(10)
    private int timeout = 3;

    /**
     * 执行器应用标识，调度端据此将实例归入同一执行器组
     */
    @NotBlank
    private String appName = "panova-boot-executor";

    /**
     * 向调度端注册的完整执行器地址；留空时由框架按内网端点地址生成
     */
    private String address = Chars.EMPTY;

    /**
     * 生成执行器注册地址时使用的 IP；留空时由框架探测
     */
    private String ip = Chars.EMPTY;

    /**
     * 执行器通信端口，0 表示直接复用主应用 Web 监听端口
     */
    @Min(0)
    @Max(65535)
    private int port = 0;

    /**
     * 执行日志文件目录
     */
    @NotBlank
    private String logPath = "./panova-data/logs/job";

    /**
     * 执行日志保留天数
     */
    @Min(0)
    private int logRetentionDays = 30;

    /**
     * 框架扫描任务处理器时跳过的包前缀
     */
    private String excludedPackage = "org.springframework.,spring.";

    /**
     * 执行器虚拟线程最大并发任务数，限制同时运行的任务数，减少连接池耗尽或触发下游限流的风险
     */
    @Min(1)
    @Max(1024)
    private int maxConcurrency = 64;
}
