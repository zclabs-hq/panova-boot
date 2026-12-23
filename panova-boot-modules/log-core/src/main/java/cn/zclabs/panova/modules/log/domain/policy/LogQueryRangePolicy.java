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

package cn.zclabs.panova.modules.log.domain.policy;

/**
 * 日志列表查询与数据源覆盖判定共用的范围限制
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
public final class LogQueryRangePolicy {

    /**
     * 日志列表未指定起点时回看的天数，不影响单据履历 API 自身的默认范围
     *
     * @since 1.0.0 - 2026-05-02
     */
    public static final int DEFAULT_LOOKBACK_DAYS = 7;

    /**
     * 日志列表允许的最大查询天数
     *
     * @since 1.0.0 - 2026-05-02
     */
    public static final int MAX_QUERY_RANGE_DAYS = 90;

    /**
     * 单据操作记录和单行履历未指定起点时回看的天数
     *
     * @since 1.0.0 - 2026-05-02
     */
    public static final int HISTORY_DEFAULT_LOOKBACK_DAYS = 90;

    /**
     * 按追踪标识读取数据变更时，在本页操作记录时间前后放宽的小时数；变更先于操作日志写入，应用与数据库的时钟也可能有偏差
     *
     * @since 1.0.0 - 2026-05-02
     */
    public static final int TRACE_CHANGE_WINDOW_HOURS = 1;

    /**
     * 按操作读取接口日志时，在操作记录时间前后放宽的小时数；接口日志在请求结束时写入，晚于请求中记录的操作
     *
     * @since 1.0.0 - 2026-05-02
     */
    public static final int API_LOG_WINDOW_HOURS = 1;

    /**
     * 单行履历查询的条数上限
     *
     * @since 1.0.0 - 2026-05-02
     */
    public static final int MAX_ROW_HISTORY_RECORDS = 500;

    private LogQueryRangePolicy() {
    }
}
