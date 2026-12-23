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

import cn.zclabs.panova.common.enums.OperationType;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.log.capture.ApiLogDraft;
import cn.zclabs.panova.plugins.log.storage.api.dto.OperationLogEventDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.entry;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 入口方法决定操作类型，内容按简体中文翻译，附加数据和附件清单按前端读取的结构写入，事务内的日志提交后合并写入
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class OperationLogRecorderTest {

    /**
     * 测试写入的操作内容 key，对应简体中文文案「调整筛选字段状态」
     */
    private static final String KEY = "system.operation.table-filter.status";

    /** 接收已冻结的日志事件 */
    private final LogDispatcher dispatcher = mock(LogDispatcher.class);

    /** 被测业务记录入口，内容按运行时的 i18n 资源翻译 */
    private final OperationLogRecorder recorder = OperationLogTestSupport.recorder(dispatcher);

    @AfterEach
    void cleanup() {
        TransactionSynchronizationManager.clear();
        RequestContextHolder.resetRequestAttributes();
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void entryMethodsDecideTheOperationType() {
        recorder.create(1L, "SO-1").record(KEY);
        recorder.update(2L, null).record(KEY);
        recorder.delete(3L, null).record(KEY);
        recorder.execute(4L, null).record(KEY);
        recorder.export(5L, null).record(KEY);
        recorder.fileUpload(6L, null, Map.of(9L, "a.pdf")).record(KEY);
        recorder.fileRemove(7L, null, Map.of(9L, "a.pdf")).record(KEY);

        assertThat(OperationLogTestSupport.dispatched(dispatcher))
            .extracting(OperationLogEventDTO::operationType, OperationLogEventDTO::bizId, OperationLogEventDTO::bizNo)
            .containsExactly(tuple(OperationType.CREATE, "1", "SO-1"), tuple(OperationType.UPDATE, "2", null),
                tuple(OperationType.DELETE, "3", null), tuple(OperationType.EXECUTE, "4", null),
                tuple(OperationType.EXPORT, "5", null), tuple(OperationType.FILE_UPLOAD, "6", null),
                tuple(OperationType.FILE_REMOVE, "7", null));
    }

    @Test
    void contentIsTranslatedToSimplifiedChineseWhateverTheUserLocale() {
        LocaleContextHolder.setLocale(Locale.US);

        recorder.fileUpload(7L, "SO-7", Map.of(9L, "a.pdf")).record("system.operation.attachment.upload", 2);

        assertThat(OperationLogTestSupport.dispatched(dispatcher)).singleElement()
            .extracting(OperationLogEventDTO::content).isEqualTo("上传附件 2 个");
    }

    @Test
    void missingKeyIsRecordedAsTheKeyItself() {
        String undefinedKey = String.join(".", "system", "operation", "not-defined");
        recorder.update(1L, null).record(undefinedKey);

        assertThat(OperationLogTestSupport.dispatched(dispatcher)).singleElement()
            .extracting(OperationLogEventDTO::content).isEqualTo(undefinedKey);
    }

    @Test
    void reasonAndExtraAreKeptAndEmptyExtraValuesAreSkipped() {
        recorder.execute(5L, "SO-1").reason("同意").extra("taskId", "1").extra("skipped", null).record(KEY);

        assertThat(OperationLogTestSupport.dispatched(dispatcher)).singleElement().satisfies(event -> {
            assertThat(event.reason()).isEqualTo("同意");
            assertThat(event.extra()).containsExactly(entry("taskId", "1"));
            assertThat(event.context()).containsEntry("instance_id", LogInstance.ID);
        });
    }

    @Test
    void logsWrittenInsideATaskCarryTheTaskIdUnlessGivenExplicitly() {
        OperationLogRecorder.callWithTask(42L, () -> {
            recorder.create(1L, "SO-1").record(KEY);
            recorder.create(2L, "SO-2").extra(OperationLogRecorder.TASK_ID_KEY, "7").record(KEY);
            return null;
        });
        recorder.create(3L, "SO-3").record(KEY);

        assertThat(OperationLogTestSupport.dispatched(dispatcher))
            .extracting(OperationLogEventDTO::extra)
            .containsExactly(Map.of("taskId", "42"), Map.of("taskId", "7"), Map.of());
    }

    @Test
    void attachmentsKeepTheGivenOrderAndWriteIdsAsText() {
        Map<Long, String> files = new LinkedHashMap<>();
        files.put(100L, "b.pdf");
        files.put(9L, "a.pdf");

        recorder.fileRemove(7L, "SO-7", files).record("system.operation.attachment.remove", files.size());

        assertThat(OperationLogTestSupport.dispatched(dispatcher)).singleElement().satisfies(event -> {
            assertThat(event.content()).isEqualTo("删除附件 2 个");
            assertThat(JsonUtils.toJson(event.extra()))
                .isEqualTo("{\"files\":[{\"id\":\"100\",\"name\":\"b.pdf\"},{\"id\":\"9\",\"name\":\"a.pdf\"}]}");
        });
    }

    @Test
    void requestThreadLinksTheApiLogOfTheCurrentRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        ApiLogDraft draft = ApiLogDraft.start(request, "1.1.1.1");

        recorder.update(1L, null).record(KEY);

        assertThat(OperationLogTestSupport.dispatched(dispatcher)).singleElement().satisfies(event -> {
            assertThat(event.apiLogId()).isEqualTo(draft.getApiLogId());
            // 操作日志不保存 IP，IP 和归属地以关联的接口日志为准
            assertThat(event.header().clientIp()).isNull();
        });
    }

    @Test
    void outsideARequestThereIsNoApiLog() {
        recorder.update(1L, null).record(KEY);

        assertThat(OperationLogTestSupport.dispatched(dispatcher)).singleElement()
            .extracting(OperationLogEventDTO::apiLogId).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void transactionCommitsOneBatchOfAlreadyFrozenEvents() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);

        recorder.create(1L, "SO001").record(KEY);
        recorder.update(1L, "SO001").reason("补充资料").record(KEY);

        verifyNoInteractions(dispatcher);
        assertThat(TransactionSynchronizationManager.getSynchronizations()).hasSize(1);
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        ArgumentCaptor<List<OperationLogEventDTO>> batch = ArgumentCaptor.forClass(List.class);
        verify(dispatcher).dispatchOperations(batch.capture());
        assertThat(batch.getValue()).extracting(OperationLogEventDTO::operationType)
            .containsExactly(OperationType.CREATE, OperationType.UPDATE);
    }

    @Test
    void rollbackDoesNotWriteCompletedOperations() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);

        recorder.create(1L, "SO001").record(KEY);
        TransactionSynchronizationManager.getSynchronizations().forEach(sync ->
            sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

        verifyNoInteractions(dispatcher);
    }

    @Test
    void captureFailureDoesNotReplaceTheBusinessOutcome() {
        MessageSource broken = mock(MessageSource.class);
        when(broken.getMessage(any(), any(), any(Locale.class))).thenThrow(new IllegalStateException("bundle broken"));
        OperationLogRecorder brokenRecorder = new OperationLogRecorder(dispatcher, broken);

        assertThatNoException().isThrownBy(() -> brokenRecorder.update(1L, null).record(KEY));
        verifyNoInteractions(dispatcher);
    }
}
