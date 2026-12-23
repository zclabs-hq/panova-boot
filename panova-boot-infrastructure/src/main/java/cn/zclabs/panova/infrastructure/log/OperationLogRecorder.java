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

package cn.zclabs.panova.infrastructure.log;

import cn.zclabs.panova.common.context.ScopedThreadLocal;
import cn.zclabs.panova.common.context.ThreadContext;
import cn.zclabs.panova.common.enums.OperationType;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.capture.ApiLogDraft;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogHeaderDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.OperationLogEventDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.PropertyKey;
import org.springframework.context.MessageSource;
import org.springframework.context.NoSuchMessageException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.*;
import java.util.function.Supplier;

/**
 * 业务操作日志入口，按操作类型创建 {@link Builder}，以 {@link Builder#record} 完成记录
 * 同一事务的日志提交后批量写入，回滚不写，无事务立即写；采集和写入失败不改变业务结果
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OperationLogRecorder {

    /**
     * 附件清单在附加数据中的键名，前端单据操作记录按此读取
     */
    private static final String FILES_KEY = "files";

    /**
     * 附加数据中后台任务 ID 的键名，前端从操作日志打开任务时按此读取
     */
    public static final String TASK_ID_KEY = "taskId";

    /**
     * 当前线程正在执行的后台任务，任务执行期间写的操作日志都带上它
     */
    private static final ScopedThreadLocal<Long> CURRENT_TASK = new ScopedThreadLocal<>();

    private final LogDispatcher logDispatcher;
    private final MessageSource messageSource;

    /**
     * 在后台任务中执行一段逻辑，期间写的操作日志在附加数据里记下任务 ID
     *
     * @param taskId 任务 ID
     * @param action 要执行的逻辑
     * @param <R>    返回值类型
     * @return {@code R} 逻辑的返回值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public static <R> R callWithTask(Long taskId, Supplier<R> action) {
        return CURRENT_TASK.callWith(taskId, action);
    }

    /**
     * 新建对象
     *
     * @param bizId 业务对象 ID
     * @param bizNo 业务单号，可为空
     * @return {@link Builder} 操作日志构建器，最后调用 record 写入
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @CheckReturnValue
    public Builder create(Object bizId, String bizNo) {
        return new Builder(this, OperationType.CREATE, bizId, bizNo);
    }

    /**
     * 修改对象，包括启停用、调整授权、改密码、绑定账号、保存设置、设为默认
     *
     * @param bizId 业务对象 ID
     * @param bizNo 业务单号，可为空
     * @return {@link Builder} 操作日志构建器，最后调用 record 写入
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @CheckReturnValue
    public Builder update(Object bizId, String bizNo) {
        return new Builder(this, OperationType.UPDATE, bizId, bizNo);
    }

    /**
     * 删除对象或清理记录
     *
     * @param bizId 业务对象 ID
     * @param bizNo 业务单号，可为空
     * @return {@link Builder} 操作日志构建器，最后调用 record 写入
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @CheckReturnValue
    public Builder delete(Object bizId, String bizNo) {
        return new Builder(this, OperationType.DELETE, bizId, bizNo);
    }

    /**
     * 对对象执行业务动作，如发布、撤回、发送、重试、手动触发、终止
     *
     * @param bizId 业务对象 ID
     * @param bizNo 业务单号，可为空
     * @return {@link Builder} 操作日志构建器，最后调用 record 写入
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @CheckReturnValue
    public Builder execute(Object bizId, String bizNo) {
        return new Builder(this, OperationType.EXECUTE, bizId, bizNo);
    }

    /**
     * 数据被导出或向外提供，如下载、分享、导出、查看完整接收地址
     *
     * @param bizId 业务对象 ID
     * @param bizNo 业务单号，可为空
     * @return {@link Builder} 操作日志构建器，最后调用 record 写入
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @CheckReturnValue
    public Builder export(Object bizId, String bizNo) {
        return new Builder(this, OperationType.EXPORT, bizId, bizNo);
    }

    /**
     * 为对象上传附件，附件清单写入附加数据的 {@code files}
     *
     * @param bizId 业务对象 ID
     * @param bizNo 业务单号，可为空
     * @param files 文件 ID 到原始文件名
     * @return {@link Builder} 操作日志构建器，最后调用 record 写入
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @CheckReturnValue
    public Builder fileUpload(Object bizId, String bizNo, Map<Long, String> files) {
        return new Builder(this, OperationType.FILE_UPLOAD, bizId, bizNo)
            .extra(FILES_KEY, attachmentsOf(files));
    }

    /**
     * 删除对象的附件，附件清单写入附加数据的 {@code files}
     *
     * @param bizId 业务对象 ID
     * @param bizNo 业务单号，可为空
     * @param files 文件 ID 到原始文件名
     * @return {@link Builder} 操作日志构建器，最后调用 record 写入
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @CheckReturnValue
    public Builder fileRemove(Object bizId, String bizNo, Map<Long, String> files) {
        return new Builder(this, OperationType.FILE_REMOVE, bizId, bizNo)
            .extra(FILES_KEY, attachmentsOf(files));
    }

    /**
     * 在调用时保存操作人、来源和内容，实际事务中登记提交后写入，否则立即写入；采集失败只记错误日志
     *
     * @param operationType 操作类型
     * @param bizId         业务对象 ID
     * @param bizNo         业务单号
     * @param reason        操作原因或意见
     * @param extra         附加数据
     * @param messageKey    操作内容的 i18n key
     * @param messageArgs   格式化参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private void record(OperationType operationType, String bizId, String bizNo, String reason, Map<String, Object> extra,
                        String messageKey, Object[] messageArgs) {
        // 1. 在调用时翻译内容并保存操作人和来源，避免提交后再读取上下文
        // 操作日志不保存 IP，IP 和归属地以关联的接口日志为准；请求线程上从草稿读取接口日志 ID
        OperationLogEventDTO event;
        try {
            ThreadContext threadContext = ThreadContext.capture();
            ApiLogDraft draft = ApiLogDraft.current();
            event = OperationLogEventDTO.builder()
                .header(LogHeaderDTO.capture(threadContext, Instant.now(), null))
                .bizId(bizId)
                .bizNo(bizNo)
                .operationType(operationType)
                .content(contentOf(messageKey, messageArgs))
                .reason(reason)
                .extra(withTask(extra))
                .apiLogId(draft == null ? null : draft.getApiLogId())
                .context(LogHeaderDTO.commonContext(threadContext, LogInstance.ID))
                .build();
        } catch (RuntimeException ex) {
            log.error("操作日志采集失败, operationType={}, bizId={}, messageKey={}", operationType, bizId, messageKey, ex);
            return;
        }

        // 2. 有事务时合并到同一个提交后回调，没有事务或无法登记回调时立即写入
        if (!TransactionSynchronizationManager.isActualTransactionActive()
            || !TransactionSynchronizationManager.isSynchronizationActive()) {
            logDispatcher.dispatchOperation(event);
            return;
        }
        OperationCommitSynchronization synchronization = TransactionSynchronizationManager.getSynchronizations().stream()
            .filter(OperationCommitSynchronization.class::isInstance).map(OperationCommitSynchronization.class::cast)
            .findFirst().orElseGet(() -> {
                OperationCommitSynchronization pending = new OperationCommitSynchronization(logDispatcher);
                TransactionSynchronizationManager.registerSynchronization(pending);
                return pending;
            });
        synchronization.events.add(event);
    }

    /**
     * 按简体中文翻译操作内容；key 不存在时写入 key 本身并记录错误日志，不使用通用错误提示代替
     *
     * @param messageKey  i18n key
     * @param messageArgs 格式化参数
     * @return {@link String} 操作内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private String contentOf(String messageKey, Object[] messageArgs) {
        try {
            return messageSource.getMessage(messageKey, messageArgs, I18nUtils.LOG_LOCALE);
        } catch (NoSuchMessageException ex) {
            log.error("操作日志内容的 i18n key 不存在，按 key 原样记录: messageKey={}", messageKey);
            return messageKey;
        }
    }

    /**
     * 附件清单转为前端读取的结构，文件 ID 写成文本，避免前端按数字解析时丢失精度
     *
     * @param files 文件 ID 到原始文件名
     * @return {@link List} 附件清单，保持传入顺序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private static List<AttachmentFile> attachmentsOf(Map<Long, String> files) {
        return files.entrySet().stream()
            .map(file -> new AttachmentFile(String.valueOf(file.getKey()), file.getValue()))
            .toList();
    }

    /**
     * 操作日志构建器，由记录器入口确定操作类型，填写参数后须调用 {@link #record} 写入
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @CheckReturnValue
    public static final class Builder {

        /**
         * 创建本构建器的记录器，调用 {@link #record} 时由它写入
         */
        private final OperationLogRecorder recorder;

        /**
         * 操作类型，由入口方法决定
         */
        private final OperationType operationType;

        /**
         * 业务对象 ID 的文本形式
         */
        private final String bizId;

        /**
         * 业务单号
         */
        private final String bizNo;

        /**
         * 附加的结构化信息，按写入顺序保存
         */
        private final Map<String, Object> extra = new LinkedHashMap<>();

        /**
         * 操作原因或意见
         */
        private String reason;

        /**
         * 只由记录器的入口方法创建
         *
         * @param recorder      记录器
         * @param operationType 操作类型
         * @param bizId         业务对象 ID
         * @param bizNo         业务单号
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-01
         */
        private Builder(OperationLogRecorder recorder, OperationType operationType, Object bizId, String bizNo) {
            this.recorder = recorder;
            this.operationType = operationType;
            this.bizId = Objects.toString(bizId, null);
            this.bizNo = bizNo;
        }

        /**
         * 填写操作原因或意见
         *
         * @param reason 原因或意见，可为空
         * @return {@link Builder} 当前构建器，用于继续链式调用
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-01
         */
        public Builder reason(String reason) {
            this.reason = reason;
            return this;
        }

        /**
         * 添加一项附加的结构化信息，如下载的文件 ID；值为空时不添加
         *
         * @param key   键名
         * @param value 值，写入时转为 JSON
         * @return {@link Builder} 当前构建器，用于继续链式调用
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-01
         */
        public Builder extra(String key, Object value) {
            if (value != null) {
                extra.put(key, value);
            }
            return this;
        }

        /**
         * 给出操作内容并写入，内容按简体中文翻译后存库，不随操作人的界面语言变化
         *
         * @param messageKey  操作内容的 i18n key，两份语言文件都要有
         * @param messageArgs 格式化参数
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-01
         */
        public void record(@PropertyKey(resourceBundle = "i18n.messages") String messageKey, Object... messageArgs) {
            recorder.record(operationType, bizId, bizNo, reason, extra, messageKey, messageArgs);
        }
    }

    /**
     * 任务执行期间写的日志补上任务 ID，调用方已写入的同名键不覆盖
     *
     * @param extra 调用方给的附加数据，可为空
     * @return {@link Map} 附加数据，不在任务中时原样返回
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private static Map<String, Object> withTask(Map<String, Object> extra) {
        Long taskId = CURRENT_TASK.peek();
        if (taskId == null || (extra != null && extra.containsKey(TASK_ID_KEY))) {
            return extra;
        }
        Map<String, Object> merged = new LinkedHashMap<>(Objects.requireNonNullElseGet(extra, Map::of));
        merged.put(TASK_ID_KEY, taskId.toString());
        return merged;
    }

    /**
     * 附加数据 {@code files} 中的一个附件，前端单据操作记录按此结构读取
     *
     * @param id   文件 ID 文本
     * @param name 原始文件名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    record AttachmentFile(String id, String name) {
    }

    /**
     * 合并当前事务同步范围内的操作记录，新建的独立事务使用自己的同步回调
     * 不在此处区分同一物理事务中的保存点或嵌套调用
     *
     * @since 1.0.0 - 2026-05-01
     */
    @RequiredArgsConstructor
    private static final class OperationCommitSynchronization implements TransactionSynchronization {
        /**
         * 日志分发器，事务提交后批量写入合并的操作记录
         */
        private final LogDispatcher logDispatcher;
        /**
         * 仅由当前事务线程追加的事件
         */
        private final List<OperationLogEventDTO> events = new ArrayList<>();

        /**
         * 成功提交后复制事件列表并同步写入，事务回滚时不会触发本回调
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-01
         */
        @Override
        public void afterCommit() {
            logDispatcher.dispatchOperations(List.copyOf(events));
        }
    }
}
