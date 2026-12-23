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
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.util.DateTimeUtils;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.slf4j.helpers.FormattingTuple;
import org.slf4j.helpers.MessageFormatter;

import java.nio.file.Path;
import java.time.Instant;
import java.util.function.Consumer;

/**
 * 定时任务当前执行的线程上下文与日志/结果读写入口
 * <p>
 * 使用普通 {@link ThreadLocal} 维护当前执行任务的参数、分片、日志写入与最终状态码，
 * 任务结束由执行引擎在 finally 中统一清理，不跨线程继承
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@Slf4j
public class PanovaJobContext {

    /**
     * 任务执行成功的结果码，与调度协议保持一致
     */
    public static final int HANDLE_CODE_SUCCESS = 200;

    /**
     * 任务执行失败的结果码，与调度协议保持一致
     */
    public static final int HANDLE_CODE_FAIL = 500;

    /**
     * 任务执行超时的结果码，与调度协议保持一致
     */
    public static final int HANDLE_CODE_TIMEOUT = 502;

    /**
     * 当前线程绑定的任务执行上下文
     */
    private static final ThreadLocal<PanovaJobContext> CONTEXT_HOLDER = new ThreadLocal<>();

    /**
     * 调度任务 ID
     */
    private final long jobId;

    /**
     * 本次触发传入的任务参数
     */
    private final String jobParam;

    /**
     * 本次执行记录 ID
     */
    private final long logId;

    /**
     * 本次触发时间（毫秒时间戳）
     */
    private final long logDateTime;

    /**
     * 任务运行日志文件路径，测试场景下可为空
     */
    @Getter
    private final Path logFile;

    /**
     * 分片索引（从 0 开始）
     */
    private final int shardIndex;

    /**
     * 总分片数
     */
    private final int shardTotal;

    /**
     * 日志行输出目标，为空时退化为调试日志输出
     */
    private final Consumer<String> logWriter;

    /**
     * 任务执行结果码，默认成功
     */
    @Getter
    private volatile int handleCode = HANDLE_CODE_SUCCESS;

    /**
     * 任务执行结果备注
     */
    @Getter
    private volatile String handleMsg;

    /**
     * 构造不含文件写入器的上下文，供单元测试和本地直接调用
     *
     * @param jobId       任务 ID
     * @param jobParam    触发参数
     * @param logId       执行记录 ID
     * @param logDateTime 触发时间戳
     * @param logFile     日志文件路径，可为空
     * @param shardIndex  分片索引
     * @param shardTotal  总分片数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public PanovaJobContext(long jobId, String jobParam, long logId, long logDateTime, Path logFile,
                            int shardIndex, int shardTotal) {
        this(jobId, jobParam, logId, logDateTime, logFile, shardIndex, shardTotal, null);
    }

    /**
     * 构造包含日志输出回调的完整上下文
     *
     * @param jobId       任务 ID
     * @param jobParam    触发参数
     * @param logId       执行记录 ID
     * @param logDateTime 触发时间戳
     * @param logFile     日志文件路径，可为空
     * @param shardIndex  分片索引
     * @param shardTotal  总分片数
     * @param logWriter   每写一行日志时调用，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public PanovaJobContext(long jobId, String jobParam, long logId, long logDateTime, Path logFile,
                            int shardIndex, int shardTotal, Consumer<String> logWriter) {
        this.jobId = jobId;
        this.jobParam = jobParam;
        this.logId = logId;
        this.logDateTime = logDateTime;
        this.logFile = logFile;
        this.shardIndex = shardIndex;
        this.shardTotal = shardTotal;
        this.logWriter = logWriter;
    }

    /**
     * 设置当前执行结果码
     *
     * @param handleCode 结果码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public void setHandleCode(int handleCode) {
        this.handleCode = handleCode;
    }

    /**
     * 设置当前执行结果备注
     *
     * @param handleMsg 结果备注
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public void setHandleMsg(String handleMsg) {
        this.handleMsg = handleMsg;
    }

    /**
     * 绑定当前线程的任务上下文
     *
     * @param context 任务上下文，传入 null 时等效于清理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static void set(PanovaJobContext context) {
        if (context == null) {
            CONTEXT_HOLDER.remove();
            return;
        }
        CONTEXT_HOLDER.set(context);
    }

    /**
     * 获取当前线程绑定的任务上下文
     *
     * @return {@link PanovaJobContext} 当前上下文，未绑定时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static PanovaJobContext current() {
        return CONTEXT_HOLDER.get();
    }

    /**
     * 清理当前线程绑定的任务上下文
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static void clear() {
        CONTEXT_HOLDER.remove();
    }

    /**
     * 获取当前任务 ID
     *
     * @return {@code long} 任务 ID，未绑定上下文时返回 -1
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static long getJobId() {
        PanovaJobContext context = CONTEXT_HOLDER.get();
        return context == null ? -1L : context.jobId;
    }

    /**
     * 获取当前任务触发参数
     *
     * @return {@link String} 任务参数，未绑定上下文时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static String getJobParam() {
        PanovaJobContext context = CONTEXT_HOLDER.get();
        return context == null ? null : context.jobParam;
    }

    /**
     * 获取当前执行记录 ID
     *
     * @return {@code long} 执行记录 ID，未绑定上下文时返回 -1
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static long getLogId() {
        PanovaJobContext context = CONTEXT_HOLDER.get();
        return context == null ? -1L : context.logId;
    }

    /**
     * 获取当前触发时间毫秒值
     *
     * @return {@code long} 触发时间戳，未绑定上下文时返回 -1
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static long getLogDateTime() {
        PanovaJobContext context = CONTEXT_HOLDER.get();
        return context == null ? -1L : context.logDateTime;
    }

    /**
     * 获取当前分片索引
     *
     * @return {@code int} 分片索引，未绑定上下文时返回 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static int getShardIndex() {
        PanovaJobContext context = CONTEXT_HOLDER.get();
        return context == null ? 0 : context.shardIndex;
    }

    /**
     * 获取总分片数
     *
     * @return {@code int} 总分片数，未绑定上下文时返回 1
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static int getShardTotal() {
        PanovaJobContext context = CONTEXT_HOLDER.get();
        return context == null ? 1 : context.shardTotal;
    }

    /**
     * 按 SLF4J {@code {}} 占位符格式写入任务执行日志
     *
     * @param pattern   消息模板
     * @param arguments 格式化参数
     * @return {@code boolean} 存在绑定上下文且写入成功时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static boolean log(String pattern, Object... arguments) {
        PanovaJobContext context = CONTEXT_HOLDER.get();
        if (context == null) {
            return false;
        }
        FormattingTuple tuple = MessageFormatter.arrayFormat(pattern, arguments);
        String message = StringUtils.defaultString(tuple.getMessage());
        if (tuple.getThrowable() != null) {
            message = message + Chars.NEWLINE + ExceptionUtils.getStackTrace(tuple.getThrowable());
        }
        return context.writeFormattedLine(message);
    }

    /**
     * 将异常堆栈写入当前任务执行日志
     *
     * @param throwable 异常对象
     * @return {@code boolean} 存在绑定上下文且写入成功时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static boolean log(Throwable throwable) {
        PanovaJobContext context = CONTEXT_HOLDER.get();
        if (context == null || throwable == null) {
            return false;
        }
        return context.writeFormattedLine(ExceptionUtils.getStackTrace(throwable));
    }

    /**
     * 标记当前任务执行成功
     *
     * @return {@code boolean} 存在绑定上下文时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static boolean handleSuccess() {
        return handleResult(HANDLE_CODE_SUCCESS, null);
    }

    /**
     * 标记当前任务执行成功并附带说明
     *
     * @param handleMsg 结果说明
     * @return {@code boolean} 存在绑定上下文时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static boolean handleSuccess(String handleMsg) {
        return handleResult(HANDLE_CODE_SUCCESS, handleMsg);
    }

    /**
     * 标记当前任务执行失败
     *
     * @return {@code boolean} 存在绑定上下文时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static boolean handleFail() {
        return handleResult(HANDLE_CODE_FAIL, null);
    }

    /**
     * 标记当前任务执行失败并附带原因
     *
     * @param handleMsg 失败原因
     * @return {@code boolean} 存在绑定上下文时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static boolean handleFail(String handleMsg) {
        return handleResult(HANDLE_CODE_FAIL, handleMsg);
    }

    /**
     * 标记当前任务执行超时
     *
     * @return {@code boolean} 存在绑定上下文时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static boolean handleTimeout() {
        return handleResult(HANDLE_CODE_TIMEOUT, null);
    }

    /**
     * 标记当前任务执行超时并附带说明
     *
     * @param handleMsg 超时说明
     * @return {@code boolean} 存在绑定上下文时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static boolean handleTimeout(String handleMsg) {
        return handleResult(HANDLE_CODE_TIMEOUT, handleMsg);
    }

    /**
     * 写入任务执行结果码与备注
     *
     * @param handleCode 结果码
     * @param handleMsg  结果说明
     * @return {@code boolean} 存在绑定上下文时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    public static boolean handleResult(int handleCode, String handleMsg) {
        PanovaJobContext context = CONTEXT_HOLDER.get();
        if (context == null) {
            return false;
        }
        context.setHandleCode(handleCode);
        context.setHandleMsg(handleMsg);
        return true;
    }

    /**
     * 将消息加上时间戳前缀后写入日志输出或调试日志
     *
     * @param content 日志正文
     * @return {@code boolean} 写入完成时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    private boolean writeFormattedLine(String content) {
        String timestamp = DateTimeUtils.DEFAULT_DATE_TIME_FORMATTER
            .format(Instant.now().atZone(TimeZones.DEFAULT_ZONE));
        String line = "%s [PanovaJob#%d-%d] %s".formatted(timestamp, jobId, logId, content);
        if (logWriter != null) {
            logWriter.accept(line);
        } else {
            log.debug("任务运行日志: {}", line);
        }
        return true;
    }
}
