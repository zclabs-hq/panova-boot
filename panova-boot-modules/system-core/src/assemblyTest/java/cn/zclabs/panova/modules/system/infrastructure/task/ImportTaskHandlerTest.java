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

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.ImportScope;
import cn.zclabs.panova.modules.system.api.enums.TaskTypeSource;
import cn.zclabs.panova.modules.system.api.file.dto.FileContentDTO;
import cn.zclabs.panova.modules.system.api.imports.ImportRejectedException;
import cn.zclabs.panova.modules.system.api.imports.dto.ImportErrorDTO;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportContext;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportPurpose;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportResult;
import cn.zclabs.panova.modules.system.api.imports.spi.Importer;
import cn.zclabs.panova.modules.system.api.task.TaskCancelledException;
import cn.zclabs.panova.modules.system.api.task.dto.TaskExecutionDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskOutcomeDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskResultFileDTO;
import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;
import cn.zclabs.panova.modules.system.application.dto.imports.ImportTaskPayloadDTO;
import cn.zclabs.panova.modules.system.application.service.SysFileService;
import cn.zclabs.panova.modules.system.application.service.SysFileTemplateService;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.entity.SysFileTemplate;
import cn.zclabs.panova.modules.system.domain.repository.SysTaskRepository;
import cn.zclabs.panova.modules.system.domain.valueobject.ImportTemplateConfig;
import cn.zclabs.panova.modules.system.infrastructure.imports.ImportErrorFileWriter;
import cn.zclabs.panova.modules.system.infrastructure.imports.ImporterRegistry;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import cn.zclabs.panova.modules.system.api.task.spi.TaskType;
import org.mockito.Answers;
import org.mockito.MockedStatic;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ImportTaskHandler} 单元测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-19
 */
@DisplayName("统一导入任务处理器测试")
class ImportTaskHandlerTest {

    /**
     * 测试租户 ID
     */
    private static final long TENANT_ID = 1L;

    /**
     * 测试模板 ID
     */
    private static final long TEMPLATE_ID = 55L;

    /**
     * 测试任务 ID
     */
    private static final long TASK_ID = 100L;

    /**
     * 模拟任务仓储
     */
    private SysTaskRepository taskRepository;

    /**
     * 模拟文件服务
     */
    private SysFileService files;

    /**
     * 模拟模板服务
     */
    private SysFileTemplateService templates;

    /**
     * 可自定义处理逻辑的测试导入器
     */
    private StubImporter importer;

    /**
     * 国际化消息源
     */
    private ResourceBundleMessageSource messageSource;

    /**
     * 被测任务处理器
     */
    private ImportTaskHandler handler;

    /**
     * 暂存任务生成的结果文件内容
     */
    private List<SavedFile> savedResultFiles;

    @BeforeEach
    void setUp() {
        taskRepository = mock(SysTaskRepository.class);
        files = mock(SysFileService.class);
        templates = mock(SysFileTemplateService.class);
        savedResultFiles = new ArrayList<>();

        messageSource = new ResourceBundleMessageSource();
        messageSource.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messageSource.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messageSource.setFallbackToSystemLocale(false);

        AtomicLong resultSeq = new AtomicLong(500L);
        when(files.createTaskResult(eq(TASK_ID), any(), any())).thenAnswer(invocation -> {
            String name = invocation.getArgument(1, String.class);
            byte[] bytes = invocation.getArgument(2, java.io.InputStream.class).readAllBytes();
            long id = resultSeq.incrementAndGet();
            savedResultFiles.add(new SavedFile(id, name, bytes));
            return SysFileVO.builder().id(id).originalName(name).sizeBytes((long) bytes.length).build();
        });

        TransactionTemplate transactions = mock(TransactionTemplate.class);
        when(transactions.execute(any())).thenAnswer(
            invocation -> invocation.<TransactionCallback<?>>getArgument(0).doInTransaction(null)
        );

        importer = new StubImporter();
        handler = new ImportTaskHandler(
            new ImporterRegistry(List.of(importer)),
            taskRepository,
            files,
            templates,
            new ImportErrorFileWriter(messageSource),
            messageSource,
            transactions
        );
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    @DisplayName("兼容旧任务的 sourceId，任务参数不是有效 JSON 时返回空值")
    void shouldSupportLegacySourceIdAndCorruptPayload() {
        String legacyJson = """
            {
              "templateId": 55,
              "businessModule": "test",
              "businessType": "row",
              "importer": "legacy",
              "sourceId": 88,
              "skipInvalid": true,
              "maxRows": 500
            }
            """;
        ImportTaskPayloadDTO parsed = JsonUtils.fromJson(legacyJson, ImportTaskPayloadDTO.class);
        assertThat(parsed.sourceIds()).containsExactly(88L);
        assertThat(parsed.firstSourceId()).isEqualTo(88L);

        ImportTaskPayloadDTO multi = JsonUtils.fromJson("""
            {"sourceId":88, "sourceIds":[10,null,20], "purpose":"row.create", "locale":"zh-CN", "timeZone":"Asia/Taipei"}
            """, ImportTaskPayloadDTO.class);
        assertThat(multi.sourceIds()).containsExactly(10L, 20L);
        assertThatThrownBy(() -> multi.sourceIds().add(99L)).isInstanceOf(UnsupportedOperationException.class);
        assertThat(multi.purpose()).isEqualTo("row.create");
        assertThat(multi.locale()).isEqualTo("zh-CN");
        assertThat(multi.timeZone()).isEqualTo("Asia/Taipei");

        String serializedNew = JsonUtils.toJson(ImportTaskPayloadDTO.builder()
            .templateId(55L)
            .purpose("row.create")
            .sourceIds(List.of(10L, 20L))
            .locale("zh-CN")
            .build());
        assertThat(serializedNew).doesNotContain("skipInvalid").doesNotContain("\"sourceId\"");

        assertThat(handler.sourceFileId(execution("{not-valid-json"))).isNull();
        assertThat(handler.requiredPermission(execution("{not-valid-json"))).isNull();
    }

    @Test
    @DisplayName("导入成功时在 writeAtomically 中复核权限并将任务 ID 记入操作日志，不生成错误文件")
    void shouldExecuteSuccessfullyWithAtomicWriteContextAndNoErrorFiles() throws IOException {
        byte[] xlsx = validXlsx(List.of(List.of("标准订单", "10")));
        stubSourceFile(77L, "orders.xlsx", "xlsx", xlsx);
        stubTemplate(1, 2000);

        AtomicReference<ImportContext> capturedCtx = new AtomicReference<>();
        importer.setBehavior((ctx, progress) -> {
            capturedCtx.set(ctx);
            ctx.writeAtomically(() -> {
            });
            return ImportResult.ok(1);
        });

        TaskProgress progress = mockProgress();
        TaskOutcomeDTO outcome;
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class);
             MockedStatic<OperationLogRecorder> opLogs = mockStatic(
                 OperationLogRecorder.class, Answers.CALLS_REAL_METHODS)) {
            outcome = handler.handle(execution(payloadJson("zh-CN", List.of(77L))), progress);
            stp.verify(() -> StpUtil.checkPermission("test:row:import"));
            opLogs.verify(() -> OperationLogRecorder.callWithTask(eq(TASK_ID), any()));
        }

        assertThat(capturedCtx.get().headerRow()).isEqualTo(1);
        assertThat(capturedCtx.get().maxRows()).isEqualTo(2000);
        assertThat(capturedCtx.get().remark()).isEqualTo("备注信息");
        assertThat(capturedCtx.get().extra()).containsEntry("k", "v");

        assertThat(outcome.resultFileId()).isNull();
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) outcome.result();
        assertThat(result).containsEntry("written", 1).containsEntry("failed", 0);
        assertThat(result).doesNotContainKeys("errorFileId", "errorFileName", "files");
        verify(files, never()).createTaskResult(anyLong(), any(), any());
        verify(progress).update(1, 0);
        verify(taskRepository).recordTotal(TASK_ID, 1);
    }

    @Test
    @DisplayName("任务详情最多保留 100 条错误，完整清单和标注后的 XLSX 均通过 createTaskResult 保存")
    void shouldPublishTruncatedInlineErrorsAndGenericPlusAnnotatedResultFiles() throws IOException {
        byte[] xlsx = validXlsx(List.of(
            List.of("坏数据", "-1"),
            List.of("好数据", "10")
        ));
        stubSourceFile(77L, "orders.xlsx", "xlsx", xlsx);
        stubSourceFile(78L, "extra.csv", "csv", "单据类型,金额\n坏CSV,-2\n".getBytes(StandardCharsets.UTF_8));
        stubTemplate(1, 5000);

        List<ImportErrorDTO> manyErrors = new ArrayList<>();
        for (int i = 0; i < 120; i++) {
            String targetFile = i % 2 == 0 ? "orders.xlsx" : "extra.csv";
            manyErrors.add(ImportErrorDTO.builder().row(2).file(targetFile).reason("第" + i + "条异常").build());
        }
        importer.setBehavior((ctx, progress) -> ImportResult.ofErrors(manyErrors));

        TaskProgress progress = mockProgress();
        TaskOutcomeDTO outcome = handler.handle(execution(payloadJson("zh-CN", List.of(77L, 78L))), progress);

        verify(progress).update(0, 120);
        assertThat(outcome.resultFileId()).isEqualTo(501L);

        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) outcome.result();
        assertThat(result.get("written")).isEqualTo(0);
        assertThat(result.get("failed")).isEqualTo(120);
        assertThat(result.get("errorFileId")).isEqualTo("501");
        assertThat(result.get("errorFileName")).isEqualTo("订单导入模板_错误清单.xlsx");

        @SuppressWarnings("unchecked")
        List<ImportErrorDTO> inline = (List<ImportErrorDTO>) result.get("errors");
        assertThat(inline).hasSize(100);

        @SuppressWarnings("unchecked")
        List<TaskResultFileDTO> resultFiles = (List<TaskResultFileDTO>) result.get("files");
        assertThat(resultFiles).hasSize(2);
        assertThat(resultFiles.get(0).fileId()).isEqualTo(501L);
        assertThat(resultFiles.get(1).fileId()).isEqualTo(502L);
        assertThat(resultFiles.get(1).name()).isEqualTo("orders_错误标注.xlsx");
        assertThat(resultFiles.get(0).size()).isEqualTo(savedResultFiles.get(0).bytes().length);
        assertThat(resultFiles.get(1).size()).isEqualTo(savedResultFiles.get(1).bytes().length);

        // 错误清单应包含全部 120 条错误，另有一行表头
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(savedResultFiles.get(0).bytes()))) {
            assertThat(wb.getSheetAt(0).getLastRowNum()).isEqualTo(120);
        }
        // 只有 orders.xlsx 生成带标注的副本，CSV 只在错误清单中列出
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(savedResultFiles.get(1).bytes()))) {
            Sheet sheet = wb.getSheetAt(0);
            assertThat(sheet.getRow(0).getCell(2).getStringCellValue()).isEqualTo("失败原因");
            assertThat(sheet.getRow(1).getCell(2).getStringCellValue()).contains("第0条异常");
        }
    }

    @Test
    @DisplayName("按发起人的语言显示业务错误，RuntimeException 只显示通用提示，任务取消或发起人失效时原样抛出异常")
    void shouldHandleRejectedBizAndRuntimeExceptionsProperly() throws IOException {
        stubSourceFile(77L, "orders.xlsx", "xlsx", validXlsx(List.of(List.of("标准订单", "10"))));
        stubTemplate(1, 5000);

        // 1. BizException 按 payload.locale 翻译（en-US）
        importer.setBehavior((ctx, progress) -> {
            throw BizException.i18n("import.purpose.invalid");
        });
        TaskOutcomeDTO bizOutcome = handler.handle(execution(payloadJson("en-US", List.of(77L))), mockProgress());
        @SuppressWarnings("unchecked")
        List<ImportErrorDTO> bizErrors = (List<ImportErrorDTO>) ((Map<String, Object>) bizOutcome.result()).get("errors");
        assertThat(bizErrors).hasSize(1);
        assertThat(bizErrors.getFirst().reason()).isEqualTo("The import purpose does not exist or is unsupported");

        // 2. 抛出 ImportRejectedException 时拒绝整批导入
        savedResultFiles.clear();
        importer.setBehavior((ctx, progress) -> {
            throw ImportRejectedException.ofKey("import.write.failed");
        });
        TaskOutcomeDTO rejectedOutcome = handler.handle(execution(payloadJson("zh-CN", List.of(77L))), mockProgress());
        @SuppressWarnings("unchecked")
        List<ImportErrorDTO> rejectedErrors = (List<ImportErrorDTO>) ((Map<String, Object>) rejectedOutcome.result())
            .get("errors");
        assertThat(rejectedErrors.getFirst().reason()).isEqualTo("本批数据未写入，请检查填写内容");

        // 3. RuntimeException 只返回通用错误提示
        savedResultFiles.clear();
        importer.setBehavior((ctx, progress) -> {
            throw new IllegalStateException("SECRET_DB_PASSWORD_LEAK");
        });
        TaskOutcomeDTO runtimeOutcome = handler.handle(execution(payloadJson("zh-CN", List.of(77L))), mockProgress());
        @SuppressWarnings("unchecked")
        List<ImportErrorDTO> runtimeErrors = (List<ImportErrorDTO>) ((Map<String, Object>) runtimeOutcome.result())
            .get("errors");
        assertThat(runtimeErrors.getFirst().reason())
            .isEqualTo("导入执行失败，请检查文件内容或联系管理员")
            .doesNotContain("SECRET_DB_PASSWORD_LEAK");

        // 4. 任务取消或发起人失效时，将 TaskCancelledException 或 task.initiator.invalid 原样交给 SysTaskService 处理
        importer.setBehavior((ctx, progress) -> {
            throw new TaskCancelledException(TASK_ID);
        });
        assertThatThrownBy(() -> handler.handle(execution(payloadJson("zh-CN", List.of(77L))), mockProgress()))
            .isInstanceOf(TaskCancelledException.class);
    }

    private void stubTemplate(int headerRow, int maxRows) {
        ImportTemplateConfig config = ImportTemplateConfig.builder()
            .purpose("row.create")
            .allowedFormats(List.of(FileFormat.XLSX, FileFormat.CSV))
            .maxFileMb(10)
            .maxRows(maxRows)
            .headerRow(headerRow)
            .build();
        SysFileTemplate template = new SysFileTemplate();
        template.setId(TEMPLATE_ID);
        template.setName("订单导入模板");
        template.setConfig(config.toJson());
        when(templates.requireImportTemplateById(TENANT_ID, TEMPLATE_ID)).thenReturn(template);
    }

    private void stubSourceFile(long fileId, String name, String ext, byte[] bytes) {
        SysFile meta = new SysFile();
        meta.setId(fileId);
        meta.setOriginalName(name);
        meta.setExtension(ext);
        meta.setSizeBytes((long) bytes.length);
        when(files.getInternalFile(fileId, TENANT_ID)).thenReturn(meta);
        when(files.openInternal(meta)).thenAnswer(ignored ->
            FileContentDTO.builder().stream(new ByteArrayInputStream(bytes)).build()
        );
    }

    private TaskExecutionDTO execution(String payloadJson) {
        return TaskExecutionDTO.builder()
            .id(TASK_ID)
            .type(TaskType.of(TaskTypeSource.SYSTEM_IMPORT))
            .tenantId(TENANT_ID)
            .ownerId(3L)
            .payload(payloadJson)
            .build();
    }

    private String payloadJson(String locale, List<Long> sourceIds) {
        return JsonUtils.toJson(ImportTaskPayloadDTO.builder()
            .templateId(TEMPLATE_ID)
            .businessModule("test")
            .businessType("row")
            .purpose("row.create")
            .sourceIds(sourceIds)
            .remark("备注信息")
            .extra(Map.of("k", "v"))
            .locale(locale)
            .timeZone("Asia/Shanghai")
            .build());
    }

    @SuppressWarnings("unchecked")
    private TaskProgress mockProgress() {
        TaskProgress progress = mock(TaskProgress.class);
        when(progress.asInitiator(any())).thenAnswer(invocation ->
            ((Supplier<?>) invocation.getArgument(0)).get()
        );
        when(progress.publish(any())).thenAnswer(invocation ->
            ((Supplier<TaskOutcomeDTO>) invocation.getArgument(0)).get()
        );
        return progress;
    }

    private byte[] validXlsx(List<List<String>> rows) throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("S");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("单据类型");
            header.createCell(1).setCellValue("金额");
            for (int i = 0; i < rows.size(); i++) {
                Row row = sheet.createRow(i + 1);
                row.createCell(0).setCellValue(rows.get(i).get(0));
                row.createCell(1).setCellValue(rows.get(i).get(1));
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    /**
     * 已保存的任务结果文件记录
     *
     * @param id    文件 ID
     * @param name  文件名
     * @param bytes 内容字节
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record SavedFile(long id, String name, byte[] bytes) {
    }

    /**
     * 可自定义处理逻辑的测试导入器
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static final class StubImporter implements Importer {

        /**
         * 自定义处理器回调
         */
        private BiFunction<ImportContext, TaskProgress, ImportResult> behavior = (ctx, p) -> ImportResult.ok(0);

        /**
         * 设置导入处理行为
         *
         * @param behavior 处理函数
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        void setBehavior(BiFunction<ImportContext, TaskProgress, ImportResult> behavior) {
            this.behavior = behavior;
        }

        @Override
        public String businessModule() {
            return "test";
        }

        @Override
        public String businessType() {
            return "row";
        }

        @Override
        public String importPermission() {
            return "test:row:import";
        }

        @Override
        public List<ImportPurpose> purposes() {
            return List.of(new ImportPurpose(
                "row.create", "test.import.create", ImportScope.LIST,
                List.of(FileFormat.XLSX, FileFormat.CSV), null
            ));
        }

        @Override
        public ImportResult handle(ImportContext ctx, TaskProgress progress) {
            return behavior.apply(ctx, progress);
        }
    }
}
