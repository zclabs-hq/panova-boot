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

package cn.zclabs.panova.common.context;

import cn.zclabs.panova.common.enums.LogSource;
import org.apache.commons.lang3.StringUtils;

import java.util.Objects;

/**
 * 执行来源、系统任务名、开放应用及代入时的真实操作人，由请求或系统任务入口设置
 *
 * @param source       执行来源，不为空
 * @param jobName      系统任务名，来源为 {@link LogSource#JOB} 时必填，其他来源为 {@code null}
 * @param appId        开放应用 ID，来源为 {@link LogSource#API} 时必填，其他来源为 {@code null}
 * @param impersonator 代入时的真实操作人，未代入时为 {@code null}
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
public record OriginContext(LogSource source, String jobName, Long appId, Impersonator impersonator) {

    /**
     * 来源必须由入口明确给出，任务名只属于系统任务入口，应用 ID 只属于开放接口入口
     */
    public OriginContext {
        Objects.requireNonNull(source, "执行来源不能为空");
        if ((source == LogSource.JOB) == StringUtils.isBlank(jobName)) {
            throw new IllegalArgumentException("系统任务入口必须带任务名，其他入口不能带任务名");
        }
        if ((source == LogSource.API) == (appId == null)) {
            throw new IllegalArgumentException("开放接口入口必须带应用 ID，其他入口不能带应用 ID");
        }
    }

    /**
     * 创建请求入口，代入审计前没有真实操作人
     *
     * @return {@link OriginContext} 来源为 {@link LogSource#WEB} 的入口
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static OriginContext web() {
        return new OriginContext(LogSource.WEB, null, null, null);
    }

    /**
     * 创建系统任务入口
     *
     * @param jobName 任务名，不能为空
     * @return {@link OriginContext} 来源为 {@link LogSource#JOB} 的入口
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static OriginContext job(String jobName) {
        return new OriginContext(LogSource.JOB, jobName, null, null);
    }

    /**
     * 创建开放接口入口，应用通过认证后设置
     *
     * @param appId 开放应用 ID，不能为空
     * @return {@link OriginContext} 来源为 {@link LogSource#API} 的入口
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static OriginContext api(Long appId) {
        return new OriginContext(LogSource.API, null, appId, null);
    }

    /**
     * 保留来源、任务名与应用 ID，补入代入时的真实操作人
     *
     * @param operator 真实操作人
     * @return {@link OriginContext} 新的入口对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public OriginContext withImpersonator(Impersonator operator) {
        return new OriginContext(source, jobName, appId, operator);
    }

    /**
     * 代入登录时的真实操作人；此时 {@link UserContext} 是被代入的用户
     *
     * @param sessionId      代入会话 ID
     * @param operatorUserId 真实操作人用户 ID
     * @param operatorName   真实操作人姓名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public record Impersonator(Long sessionId, Long operatorUserId, String operatorName) {
    }
}
