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

package cn.zclabs.panova.modules.system.infrastructure.task;

import cn.zclabs.panova.modules.sales.domain.constants.SalesFileTypes;
import cn.zclabs.panova.common.enums.OperationType;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.OperationLogTestSupport;
import cn.zclabs.panova.modules.system.domain.constants.SystemTaskTypes;
import cn.zclabs.panova.modules.system.api.enums.FileUploadMode;
import cn.zclabs.panova.modules.system.api.file.spi.FileAccessProvider;
import cn.zclabs.panova.modules.system.api.task.dto.TaskExecutionDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskPreparationDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskSubmitCommandDTO;
import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;
import cn.zclabs.panova.modules.system.application.assembler.SysFileAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileTaskResultDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileUploadDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileUploadItemDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileUploadPayloadDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileUploadPreparationDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileUploadPrepareDTO;
import cn.zclabs.panova.modules.system.application.guard.FileAccessGuard;
import cn.zclabs.panova.modules.system.application.service.SysFileService;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileUploadPrepareVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import cn.zclabs.panova.modules.system.infrastructure.file.FileAccessRegistry;
import cn.zclabs.panova.plugins.file.storage.api.dto.StoredFileObjectDTO;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * 单据文件上传处理器测试：准备时检查单据写权限，后端接收只收合格文件，确认时直传文件只登记一次并逐个给出结果，
 * 到期时只清理直传的合格对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-23
 */
class SysFileUploadTaskHandlerTest {

    /** 文件服务替身 */
    private final SysFileService files = mock(SysFileService.class);

    /** 进度替身 */
    private final TaskProgress progress = mock(TaskProgress.class);

    /** 销售订单的单据访问判断替身 */
    private final FileAccessProvider orders = mock(FileAccessProvider.class);

    /** 上传内容 */
    private final InputStream input = new ByteArrayInputStream(new byte[]{1});

    /**
     * 接收操作日志的分发器，测试从中读取写入的日志
     */
    private final LogDispatcher logDispatcher = mock(LogDispatcher.class);

    /** 被测处理器，访问判断登记好业务类型后再创建 */
    private SysFileUploadTaskHandler handler;

    @BeforeEach
    void setUp() {
        var messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        new I18nUtils(messages);
        LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
        when(orders.businessType()).thenReturn(SalesFileTypes.ORDER);
        when(orders.canWrite(7L)).thenReturn(true);
        handler = new SysFileUploadTaskHandler(files, new SysFileAssemblerImpl(),
            new FileAccessGuard(new FileAccessRegistry(List.of(orders))), OperationLogTestSupport.recorder(logDispatcher));
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void prepareNeedsWriteAccessAndADeclaredCategory() {
        when(orders.canWrite(7L)).thenReturn(false);

        assertThatThrownBy(() -> handler.prepareBrowser(prepare("CONTRACT")))
            .isInstanceOfSatisfying(BizException.class,
                error -> assertThat(error.getResultCode()).isEqualTo(ResultCode.DATA_PERMISSION_DENIED));
        when(orders.canWrite(7L)).thenReturn(true);
        assertThatThrownBy(() -> handler.prepareBrowser(prepare("INVOICE"))).isInstanceOfSatisfying(BizException.class,
            error -> assertThat(error.getMessageKey()).isEqualTo("file.category.invalid"));
        verifyNoInteractions(files);
    }

    @Test
    void prepareRecordsTheCheckedFilesAndAsksToFinishWhenEveryFileIsRejected() {
        var payload = new SysFileUploadPayloadDTO(FileUploadMode.PRESIGNED_PUT, "rustfs", "CONTRACT", Instant.now(),
            List.of(rejected(0, "a.exe"), rejected(1, "b.exe")));
        Instant urlExpiry = Instant.now().plusSeconds(3600);
        List<SysFileUploadPrepareVO.Item> items = List.of(new SysFileUploadPrepareVO.Item(0, null, Map.of(), "不允许"),
            new SysFileUploadPrepareVO.Item(1, null, Map.of(), "不允许"));
        when(files.prepareUploads(any(), eq("SO-7"), eq("CONTRACT")))
            .thenReturn(new SysFileUploadPreparationDTO(payload, items, urlExpiry));

        TaskPreparationDTO prepared = handler.prepareBrowser(prepare("CONTRACT"));

        assertThat(prepared.task().total()).isEqualTo(2);
        assertThat(prepared.task().payload()).isSameAs(payload);
        assertThat(prepared.task().businessId()).isEqualTo(7L);
        assertThat(prepared.executable()).isFalse();
        assertThat(prepared.expiresAt()).isBetween(Instant.now().plus(Duration.ofMinutes(119)),
            Instant.now().plus(Duration.ofMinutes(121)));
        assertThat(prepared.response().apply(5L)).isEqualTo(SysFileUploadPrepareVO.builder().taskId(5L)
            .mode(FileUploadMode.PRESIGNED_PUT).expiresAt(urlExpiry).files(items).build());
    }

    @Test
    void serverUploadsAcceptOnlyTheCheckedFilesAndUseTheTaskRecord() {
        var payload = new SysFileUploadPayloadDTO(FileUploadMode.SERVER, "local", "CONTRACT", Instant.now(),
            List.of(accepted(0, "a.pdf", null), rejected(1, "b.exe")));
        SysFileVO created = SysFileVO.builder().id(9L).originalName("a.pdf").build();
        when(files.upload(any(), eq(input))).thenReturn(created);

        assertThat(handler.receive(execution(payload, null), 0, "a.pdf", input))
            .isEqualTo(new SysFileTaskResultDTO.File(0, "a.pdf", 9L, null));

        verify(files).upload(SysFileUploadDTO.builder().name("a.pdf").businessModule("sales").businessType("order")
            .businessId(7L).businessNo("SO-7").category("CONTRACT").build(), input);
        assertTaskInvalid(() -> handler.receive(execution(payload, null), 1, "b.exe", input));
        assertTaskInvalid(() -> handler.receive(execution(payload, null), 2, "c.pdf", input));
    }

    @Test
    void completeRegistersDirectUploadsOnceAndReportsEveryFile() {
        var payload = new SysFileUploadPayloadDTO(FileUploadMode.PRESIGNED_PUT, "rustfs", "CONTRACT", Instant.now(),
            List.of(accepted(0, "ok.pdf", "k/0"), accepted(1, "fake.pdf", "k/1"), rejected(2, "c.exe")));
        StoredFileObjectDTO stored = new StoredFileObjectDTO("rustfs", "k/0", "ok.pdf", "pdf", "application/pdf", 10);
        when(files.verifyUploaded("rustfs", payload.items().get(0))).thenReturn(stored);
        when(files.verifyUploaded("rustfs", payload.items().get(1))).thenThrow(BizException.i18n("file.type.invalid"));
        SysFileVO registered = SysFileVO.builder().id(100L).originalName("ok.pdf").businessNo("SO-7").build();
        when(files.registerUploaded(eq(stored), any())).thenReturn(registered);

        Object result = handler.complete(execution(payload, null), progress);

        ArgumentCaptor<SysFileUploadDTO> owner = ArgumentCaptor.forClass(SysFileUploadDTO.class);
        verify(files).registerUploaded(eq(stored), owner.capture());
        assertThat(owner.getValue()).isEqualTo(SysFileUploadDTO.builder().name("ok.pdf").businessModule("sales")
            .businessType("order").businessId(7L).businessNo("SO-7").category("CONTRACT").build());
        assertThat(((SysFileTaskResultDTO) result).files()).containsExactly(
            new SysFileTaskResultDTO.File(0, "ok.pdf", 100L, null),
            new SysFileTaskResultDTO.File(1, "fake.pdf", null, "文件内容与类型不匹配"),
            new SysFileTaskResultDTO.File(2, "c.exe", null, "不允许"));
        verify(progress).update(1, 2);
        verifyNoMoreInteractions(progress);
        assertThat(OperationLogTestSupport.dispatched(logDispatcher)).singleElement().satisfies(event -> {
            assertThat(event.operationType()).isEqualTo(OperationType.FILE_UPLOAD);
            assertThat(event.bizId()).isEqualTo("7");
            assertThat(event.bizNo()).isEqualTo("SO-7");
            assertThat(event.content()).isEqualTo("上传附件 1 个");
            assertThat(JsonUtils.toJson(event.extra())).isEqualTo("{\"files\":[{\"id\":\"100\",\"name\":\"ok.pdf\"}]}");
        });
    }

    @Test
    void completeNeedsWriteAccessBeforeRegistering() {
        var payload = new SysFileUploadPayloadDTO(FileUploadMode.PRESIGNED_PUT, "rustfs", null, Instant.now(),
            List.of(accepted(0, "ok.pdf", "k/0")));
        when(orders.canWrite(7L)).thenReturn(false);

        assertThatThrownBy(() -> handler.complete(execution(payload, null), progress)).isInstanceOf(BizException.class);
        verifyNoInteractions(files, progress);
    }

    @Test
    void completeSummarizesServerUploadsRecordedDuringUpload() {
        var payload = new SysFileUploadPayloadDTO(FileUploadMode.SERVER, "local", null, Instant.now(),
            List.of(accepted(0, "a.pdf", null), accepted(1, "b.pdf", null)));
        var recorded = new SysFileTaskResultDTO(List.of(new SysFileTaskResultDTO.File(0, "a.pdf", 9L, null)));

        Object result = handler.complete(execution(payload, recorded), progress);

        assertThat(((SysFileTaskResultDTO) result).files()).containsExactly(
            new SysFileTaskResultDTO.File(0, "a.pdf", 9L, null),
            new SysFileTaskResultDTO.File(1, "b.pdf", null, "文件没有上传完成"));
        verify(progress).update(1, 1);
        verifyNoInteractions(logDispatcher);
    }

    @Test
    void expiryRemovesUnregisteredDirectUploadsSinceThePreparation() {
        Instant preparedAt = Instant.parse("2026-10-28T08:00:00Z");
        var payload = new SysFileUploadPayloadDTO(FileUploadMode.PRESIGNED_PUT, "rustfs", null, preparedAt, List.of(
            accepted(0, "a.pdf", "k/a.pdf"), rejected(1, "b.exe")));

        handler.expire(execution(payload, null));

        verify(files).removeUnregisteredObjects("rustfs", List.of("k/a.pdf"), preparedAt.minus(Duration.ofMinutes(10)));
    }

    @Test
    void serverUploadsHaveNothingToRemove() {
        var payload = new SysFileUploadPayloadDTO(FileUploadMode.SERVER, "local", null, Instant.now(), List.of(
            accepted(0, "a.pdf", null)));

        handler.expire(execution(payload, null));

        verifyNoInteractions(files);
    }

    /**
     * 断言上传任务拒绝了这个文件
     *
     * @param call 接收调用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private static void assertTaskInvalid(ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BizException.class,
            error -> assertThat(error.getMessageKey()).isEqualTo("file.upload.task-invalid"));
    }

    /**
     * 销售订单 7 的准备请求，两个文件
     *
     * @param category 附件类型
     * @return {@link TaskSubmitCommandDTO} 发起请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private static TaskSubmitCommandDTO prepare(String category) {
        var dto = new SysFileUploadPrepareDTO();
        dto.setCategory(category);
        dto.setFiles(List.of(new SysFileUploadItemDTO("a.exe", 1L), new SysFileUploadItemDTO("b.exe", 1L)));
        return TaskSubmitCommandDTO.builder().type(SystemTaskTypes.FILE_UPLOAD).businessModule("sales")
            .businessType("order").businessId(7L).businessNo("SO-7").total(2).payload(dto).build();
    }

    /**
     * 销售订单 7 的上传任务 5
     *
     * @param payload 任务输入
     * @param result  上传时记下的结果，可为空
     * @return {@link TaskExecutionDTO} 执行信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private static TaskExecutionDTO execution(SysFileUploadPayloadDTO payload, SysFileTaskResultDTO result) {
        return new TaskExecutionDTO(5L, SystemTaskTypes.FILE_UPLOAD, 10L, 1L, "sales", "order", 7L, "SO-7",
            payload.items().size(), JsonUtils.toJson(payload), result == null ? null : JsonUtils.toJson(result), null);
    }

    /**
     * 准备阶段合格的文件
     *
     * @param index     批内序号
     * @param name      文件名
     * @param objectKey 对象键，后端接收时为空
     * @return {@link SysFileUploadPayloadDTO.Item} 合格文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private static SysFileUploadPayloadDTO.Item accepted(int index, String name, String objectKey) {
        return new SysFileUploadPayloadDTO.Item(index, name, "pdf", "application/pdf", 10, objectKey, null);
    }

    /**
     * 准备阶段不合格的文件
     *
     * @param index 批内序号
     * @param name  文件名
     * @return {@link SysFileUploadPayloadDTO.Item} 不合格文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-23
     */
    private static SysFileUploadPayloadDTO.Item rejected(int index, String name) {
        return new SysFileUploadPayloadDTO.Item(index, name, null, null, 1, null, "不允许");
    }
}
