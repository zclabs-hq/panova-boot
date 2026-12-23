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

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.infrastructure.sensitive.Sensitive;
import cn.zclabs.panova.infrastructure.sensitive.SensitiveSerializer;
import cn.zclabs.panova.infrastructure.sensitive.SensitiveSerializerModifier;
import cn.zclabs.panova.infrastructure.sensitive.SensitiveType;
import cn.zclabs.panova.infrastructure.sensitive.UnmaskAuthorizer;
import cn.zclabs.panova.modules.system.api.dict.SysDictApi;
import cn.zclabs.panova.modules.system.api.enums.ExportOutputMode;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.FileTemplateType;
import cn.zclabs.panova.modules.system.api.enums.TaskTypeSource;
import cn.zclabs.panova.modules.system.api.enums.WatermarkLayout;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportDataCommandDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportDatasetColumnDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportFileCommandDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportTaskCommandDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportTimeFieldDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportTimeRangeDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.WatermarkDTO;
import cn.zclabs.panova.modules.system.api.exports.spi.ExportColumn;
import cn.zclabs.panova.modules.system.api.exports.spi.Exporter;
import cn.zclabs.panova.modules.system.api.file.dto.FileContentDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskExecutionDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskOutcomeDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskResultFileDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskSubmitCommandDTO;
import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;
import cn.zclabs.panova.modules.system.application.dto.exports.ExportDataTaskPayloadDTO;
import cn.zclabs.panova.modules.system.application.dto.exports.ExportTaskPayloadDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileUploadDTO;
import cn.zclabs.panova.modules.system.application.dto.template.TemplateSnapshotDTO;
import cn.zclabs.panova.modules.system.application.service.SysExportApiService;
import cn.zclabs.panova.modules.system.application.service.SysFileService;
import cn.zclabs.panova.modules.system.application.service.SysFileTemplateService;
import cn.zclabs.panova.modules.system.application.service.SysSettingValueService;
import cn.zclabs.panova.modules.system.application.service.SysTaskService;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import cn.zclabs.panova.modules.system.domain.entity.SysFileTemplate;
import cn.zclabs.panova.modules.system.domain.repository.SysTaskRepository;
import cn.zclabs.panova.modules.system.domain.setting.ExcelSetting;
import cn.zclabs.panova.modules.system.domain.valueobject.DatasetTemplateConfig;
import cn.zclabs.panova.modules.system.domain.valueobject.ExportTemplateConfig;
import cn.zclabs.panova.modules.system.infrastructure.exports.DatasetExportGenerator;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExportModelBuilder;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExportTestOrder;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.FieldPermissionCatalog;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExporterRegistry;
import cn.zclabs.panova.modules.system.infrastructure.template.GotenbergClient;
import cn.zclabs.panova.modules.system.infrastructure.template.TemplateRenderer;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.support.StaticMessageSource;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import java.util.zip.ZipFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证单据分包、PDF 合并页数超限后的处理、附件存档、并发限制和数据导出流程
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
class ExportDocumentAndDataTaskTest {

    @AfterEach
    void clearContext() {
        UserContextHolder.clear();
    }

    @Test
    void exporterRegistryForbidsLabelAndMetaRecordKeys() {
        Exporter<?> labelExporter = mock(Exporter.class);
        when(labelExporter.businessModule()).thenReturn("sales");
        when(labelExporter.businessType()).thenReturn("order");
        when(labelExporter.recordKey()).thenReturn("label");

        assertThatThrownBy(() -> new ExporterRegistry(List.of(labelExporter)))
            .isInstanceOf(IllegalArgumentException.class);

        Exporter<?> metaExporter = mock(Exporter.class);
        when(metaExporter.businessModule()).thenReturn("sales");
        when(metaExporter.businessType()).thenReturn("order");
        when(metaExporter.recordKey()).thenReturn("meta");

        assertThatThrownBy(() -> new ExporterRegistry(List.of(metaExporter)))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void modelBuilderTranslatesLabelsDictsAndExampleByDocumentLocale() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage("sales.order.export.billType", Locale.US, "Order type");
        messages.addMessage("sales.order.export.billType", Locale.SIMPLIFIED_CHINESE, "单据类型");
        SysDictApi dict = mock(SysDictApi.class);
        when(dict.getLabel("sales_bill_type", "STANDARD", Locale.US)).thenReturn("Standard order");

        ExportModelBuilder modelBuilder = new ExportModelBuilder(dict, JsonMapper.builder().build(), messages,
            mock(FieldPermissionCatalog.class), FieldPermissionAuthorizer.ALLOW_ALL);
        @SuppressWarnings("unchecked")
        Exporter<LocalizedOrderVO> exporter = mock(Exporter.class);
        when(exporter.businessModule()).thenReturn("sales");
        when(exporter.businessType()).thenReturn("order");
        when(exporter.recordKey()).thenReturn("order");
        when(exporter.recordType()).thenReturn(LocalizedOrderVO.class);
        LocalizedOrderVO enOrder = new LocalizedOrderVO("SO-EN", "STANDARD", "English note");
        when(exporter.example(Locale.US)).thenReturn(enOrder);

        assertThat(modelBuilder.labels(exporter, Locale.US)).containsEntry("order.billType", "Order type");

        @SuppressWarnings("unchecked")
        Map<String, Object> orderModel = (Map<String, Object>) modelBuilder
            .buildExample(exporter, ZoneId.of("UTC"), Locale.US).get("order");
        assertThat(orderModel)
            .containsEntry("billNo", "SO-EN")
            .containsEntry("billType", "Standard order")
            .containsEntry("remark", "English note");
    }

    @Test
    void exportUsesJacksonForMaskedAndCustomText() {
        var module = new SimpleModule();
        module.setSerializerModifier(new SensitiveSerializerModifier(UnmaskAuthorizer.NEVER));
        var mapper = JsonMapper.builder().addModule(module).build();
        var builder = new ExportModelBuilder(mock(SysDictApi.class), mapper, new StaticMessageSource(),
            mock(FieldPermissionCatalog.class), FieldPermissionAuthorizer.ALLOW_ALL);
        @SuppressWarnings("unchecked")
        Exporter<LocalizedOrderVO> exporter = mock(Exporter.class);
        when(exporter.recordType()).thenReturn(LocalizedOrderVO.class);
        when(exporter.recordKey()).thenReturn("order");
        when(exporter.example()).thenReturn(new LocalizedOrderVO("SO-01", "STANDARD", "13800138000"));
        var sample = (Map<?, ?>) builder.buildExample(exporter, ZoneId.of("UTC")).get("order");
        assertThat(sample.get("remark")).isEqualTo("138****8000");

        // 模块注册的文本转换也应生效，字段上不一定有注解
        var custom = new SimpleModule();
        custom.addSerializer(String.class, new SensitiveSerializer(SensitiveType.PHONE, UnmaskAuthorizer.NEVER));
        var customBuilder = new ExportModelBuilder(mock(SysDictApi.class), JsonMapper.builder().addModule(custom).build(),
            new StaticMessageSource(), mock(FieldPermissionCatalog.class), FieldPermissionAuthorizer.ALLOW_ALL);
        var record = customBuilder.buildRecords(ExportTestOrder.exporter(), List.of(1L), ZoneId.of("UTC")).getFirst();
        assertThat(((Map<?, ?>) record.model().get("order")).get("billNo")).isEqualTo("*****");
    }

    @Test
    void documentExportBatchesIntoZipPartsAndArchivesOnlyWhenEnabled() throws Exception {
        Exporter<ExportTestOrder> exporter = ExportTestOrder.exporter();
        when(exporter.load(anyList())).thenAnswer(call -> call.<List<Long>>getArgument(0).stream()
            .map(ExportTestOrder::of).toList());

        SysDictApi dict = mock(SysDictApi.class);
        when(dict.getLabel(anyString(), anyString())).thenReturn("标准");
        ExportModelBuilder modelBuilder = ExportTestOrder.modelBuilder(dict);

        SysFileService files = mock(SysFileService.class);
        AtomicLong fileSeq = new AtomicLong(100L);
        List<byte[]> uploadedZips = new ArrayList<>();
        when(files.createTaskResult(eq(71L), anyString(), any(InputStream.class))).thenAnswer(call -> {
            uploadedZips.add(call.<InputStream>getArgument(2).readAllBytes());
            return SysFileVO.builder().id(fileSeq.getAndIncrement()).build();
        });

        OperationLogRecorder operationLog = mock(OperationLogRecorder.class);
        OperationLogRecorder.Builder logBuilder = mock(OperationLogRecorder.Builder.class);
        when(operationLog.export(any(), any())).thenReturn(logBuilder);

        GotenbergClient gotenberg = mock(GotenbergClient.class);
        ExportTaskHandler handler = new ExportTaskHandler(mock(SysTaskRepository.class), files,
            new ExporterRegistry(List.of(exporter)), new TemplateRenderer(gotenberg), gotenberg,
            mock(SecretCipher.class), modelBuilder, operationLog, new StaticMessageSource());

        // 每包最多两份，五张单据应分成三包，启用存档后还应生成五份附件和五条日志
        TemplateSnapshotDTO archivedSnapshot = TemplateSnapshotDTO.builder()
            .businessModule("sales").businessType("order").code("doc-html").name("销售单据").locale("zh-CN")
            .businessName("销售订单").labels(Map.of("order.billType", "单据类型"))
            .archiveFile(true).versions(Map.of(FileFormat.HTML, 1))
            .sources(Map.of(FileFormat.HTML, "<p>{{label.order.billType}}: {{order.billNo}}</p>"
                .getBytes(StandardCharsets.UTF_8)))
            .brand(Map.of("companyName", "Test", "footer", "")).custom(Map.of()).build();
        ExportTaskPayloadDTO archivedPayload = ExportTaskPayloadDTO.builder()
            .template(archivedSnapshot)
            .recordIds(List.of(1L, 2L, 3L, 4L, 5L))
            .formats(List.of(FileFormat.HTML))
            .outputMode(ExportOutputMode.EACH)
            .locale("zh-CN")
            .timeZone("Asia/Shanghai")
            .maxExportDocuments(100)
            .zipPartMaxFiles(2)
            .zipPartMaxMb(50)
            .mergedPdfMaxPages(500)
            .build();

        TaskOutcomeDTO outcome = handler.handle(
            TaskExecutionDTO.builder().id(71L).payload(JsonUtils.toJson(archivedPayload)).build(),
            progress());

        assertThat(outcome.resultFileId()).isEqualTo(100L);
        assertThat(uploadedZips).hasSize(3);
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) outcome.result();
        @SuppressWarnings("unchecked")
        List<TaskResultFileDTO> resultFiles = (List<TaskResultFileDTO>) result.get("files");
        assertThat(resultFiles).extracting(TaskResultFileDTO::name)
            .containsExactly("销售单据_01.zip", "销售单据_02.zip", "销售单据_03.zip");
        assertThat(resultFiles).extracting(TaskResultFileDTO::range)
            .containsExactly("1-2", "3-4", "5-5");

        verify(files, times(5)).create(any(SysFileUploadDTO.class), any(InputStream.class));
        verify(logBuilder, times(5)).record(eq("system.operation.export.record"), eq("销售单据"));

        // 关闭存档时既不保存附件也不记操作日志
        SysFileService unarchivedFiles = mock(SysFileService.class);
        when(unarchivedFiles.createTaskResult(eq(72L), anyString(), any(InputStream.class)))
            .thenReturn(SysFileVO.builder().id(200L).build());
        OperationLogRecorder unarchivedLog = mock(OperationLogRecorder.class);
        ExportTaskHandler unarchivedHandler = new ExportTaskHandler(mock(SysTaskRepository.class), unarchivedFiles,
            new ExporterRegistry(List.of(exporter)), new TemplateRenderer(gotenberg), gotenberg,
            mock(SecretCipher.class), modelBuilder, unarchivedLog, new StaticMessageSource());
        ExportTaskPayloadDTO unarchivedPayload = archivedPayload.toBuilder()
            .template(TemplateSnapshotDTO.builder()
                .businessModule("sales").businessType("order").code("doc-html").name("销售单据")
                .archiveFile(false).versions(Map.of(FileFormat.HTML, 1))
                .sources(archivedSnapshot.sources()).brand(archivedSnapshot.brand()).custom(Map.of()).build())
            .recordIds(List.of(1L, 2L))
            .zipPartMaxFiles(10)
            .build();

        unarchivedHandler.handle(
            TaskExecutionDTO.builder().id(72L).payload(JsonUtils.toJson(unarchivedPayload)).build(),
            progress());
        verify(unarchivedFiles, never()).create(any(SysFileUploadDTO.class), any(InputStream.class));
        verify(unarchivedLog, never()).export(any(), any());
        assertThat(handler.submitLogKey()).isNull();
        assertThat(handler.finishLogKey()).isNull();
        assertThat(ExportTaskPayloadDTO.builder().build().effectiveMergedPdfMaxPages()).isEqualTo(2_000);
    }

    @Test
    void mergedPdfAutoDowngradesToIndividualZipEntriesWhenPagesExceedLimit() throws Exception {
        Exporter<ExportTestOrder> exporter = ExportTestOrder.exporter();
        when(exporter.load(anyList())).thenAnswer(call -> call.<List<Long>>getArgument(0).stream()
            .map(ExportTestOrder::of).toList());

        ExportModelBuilder modelBuilder = ExportTestOrder.modelBuilder(mock(SysDictApi.class));
        GotenbergClient gotenberg = mock(GotenbergClient.class);
        byte[] fourPagePdf = "%PDF-1.7\n1 0 obj << /Type /Pages /Count 4 >> endobj\n%%EOF"
            .getBytes(StandardCharsets.ISO_8859_1);
        when(gotenberg.convert(eq(FileFormat.HTML), any(), anyString(), anyString(), any(), any()))
            .thenReturn(fourPagePdf);
        when(gotenberg.protect(any(), any(WatermarkDTO.class), any())).thenAnswer(call -> call.getArgument(0));

        SysFileService files = mock(SysFileService.class);
        List<byte[]> stored = new ArrayList<>();
        when(files.createTaskResult(eq(81L), anyString(), any(InputStream.class))).thenAnswer(call -> {
            stored.add(call.<InputStream>getArgument(2).readAllBytes());
            return SysFileVO.builder().id(810L).build();
        });

        ExportTaskHandler handler = new ExportTaskHandler(mock(SysTaskRepository.class), files,
            new ExporterRegistry(List.of(exporter)), new TemplateRenderer(gotenberg), gotenberg,
            mock(SecretCipher.class), modelBuilder, mock(OperationLogRecorder.class, RETURNS_MOCKS), new StaticMessageSource());

        TemplateSnapshotDTO snapshot = TemplateSnapshotDTO.builder()
            .businessModule("sales").businessType("order").code("order-pdf").name("合并单据")
            .pdfSource(FileFormat.HTML).archiveFile(false)
            .versions(Map.of(FileFormat.PDF, 1))
            .sources(Map.of(FileFormat.HTML, "<p>{{order.billNo}}</p>".getBytes(StandardCharsets.UTF_8)))
            .brand(Map.of("companyName", "Test", "footer", "")).custom(Map.of()).build();

        // 两份 PDF 共八页，超过五页的合并上限，应直接打包为 ZIP，不调用 merge
        ExportTaskPayloadDTO payload = ExportTaskPayloadDTO.builder()
            .template(snapshot)
            .recordIds(List.of(1L, 2L))
            .formats(List.of(FileFormat.PDF))
            .outputMode(ExportOutputMode.MERGED_PDF)
            .watermark(WatermarkDTO.builder().text("TEST").layout(WatermarkLayout.TILE).angle(30).build())
            .locale("zh-CN")
            .timeZone("UTC")
            .maxExportDocuments(100)
            .zipPartMaxFiles(10)
            .zipPartMaxMb(10)
            .mergedPdfMaxPages(5)
            .build();

        TaskOutcomeDTO outcome = handler.handle(
            TaskExecutionDTO.builder().id(81L).payload(JsonUtils.toJson(payload)).build(),
            progress());

        verify(gotenberg, never()).merge(any());
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) outcome.result();
        assertThat(result).containsEntry("downgraded", true);
        assertThat(result.get("downgradeReason").toString()).contains("5");
        @SuppressWarnings("unchecked")
        List<TaskResultFileDTO> resultFiles = (List<TaskResultFileDTO>) result.get("files");
        assertThat(resultFiles).hasSize(1);
        assertThat(resultFiles.getFirst().name()).isEqualTo("合并单据.zip");

        java.nio.file.Path tmpZip = java.nio.file.Files.createTempFile("downgraded-", ".zip");
        try {
            java.nio.file.Files.write(tmpZip, stored.getFirst());
            try (ZipFile zip = new ZipFile(tmpZip.toFile())) {
                assertThat(zip.size()).isEqualTo(2);
            }
        } finally {
            java.nio.file.Files.deleteIfExists(tmpZip);
        }
    }

    @Test
    void apiServiceReadsMaxConcurrentAndEnforcesDatasetOneMillionRowLimit() {
        UserContextHolder.set(UserContext.builder()
            .userId(10L)
            .account("admin")
            .session(UserContext.Session.workspace(88L))
            .timeZone("Asia/Shanghai")
            .build());

        SysTaskRepository taskRepository = mock(SysTaskRepository.class);
        SysFileTemplateService templateService = mock(SysFileTemplateService.class);
        SysSettingValueService settingService = mock(SysSettingValueService.class);
        SysTaskService taskService = mock(SysTaskService.class);
        GotenbergClient gotenberg = mock(GotenbergClient.class);

        Exporter<ExportTestOrder> exporter = ExportTestOrder.exporter();
        when(exporter.datasetPermission()).thenReturn("sls:order:export-data");
        when(exporter.timeFields()).thenReturn(List.of(
            ExportTimeFieldDTO.builder().key("createdAt").label("创建时间").build()));
        when(exporter.count(any())).thenReturn(1_000_001L);

        when(settingService.getExcelSetting(88L)).thenReturn(
            ExcelSetting.builder()
                .maxExportDocuments(10_000)
                .zipPartMaxFiles(1_000)
                .zipPartMaxMb(500)
                .mergedPdfMaxPages(2_000)
                .maxConcurrent(3)
                .taskListDays(30)
                .build());

        List<ExportDatasetColumnDTO> columns = List.of(
            ExportDatasetColumnDTO.builder().key("order.billNo").header("单据号").optional(false).locked(true).build());
        SysFileTemplate datasetTemplate = SysFileTemplate.builder()
            .id(501L)
            .tenantId(88L)
            .businessModule("sales")
            .businessType("order")
            .templateType(FileTemplateType.DATASET)
            .code("order-csv")
            .name("订单明细 CSV")
            .fileFormat(FileFormat.CSV)
            .status(CommonStatus.ENABLED.getCode())
            .config(DatasetTemplateConfig.builder()
                .columns(columns).timeField("createdAt").maxSpanDays(30).build().toJson())
            .build();
        when(templateService.requireDatasetTemplate(exporter, 501L)).thenReturn(datasetTemplate);

        SysExportApiService apiService = new SysExportApiService(
            new ExporterRegistry(List.of(exporter)),
            taskRepository,
            templateService,
            settingService,
            taskService,
            ExportTestOrder.modelBuilder(mock(SysDictApi.class)),
            gotenberg,
            mock(SecretCipher.class),
            new TemplateRenderer(gotenberg));

        // 超过 1,000,000 行上限立即拦截并提示缩短时间范围
        ExportDataCommandDTO overLimitCmd = ExportDataCommandDTO.builder()
            .templateId(501L)
            .locale("zh-CN")
            .timeRange(ExportTimeRangeDTO.builder()
                .field("createdAt")
                .start(LocalDate.of(2026, 12, 1))
                .end(LocalDate.of(2026, 12, 10))
                .build())
            .columns(List.of("order.billNo"))
            .build();
        assertThatThrownBy(() -> apiService.submitDatasetTask(exporter, overLimitCmd))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("export.data.rows.exceeded"));

        // 并发上限为 3，已有两个任务时仍可提交包含 100 条记录的 SYSTEM_EXPORT_DATA 任务
        when(exporter.count(any())).thenReturn(100L);
        when(taskRepository.countActive(88L, 10L, TaskTypeSource.SYSTEM_EXPORT_DATA.getKey())).thenReturn(2L);
        when(taskService.submit(any())).thenReturn(9001L);

        FilterExpression.Rule rule = new FilterExpression.Rule();
        rule.setFieldKey("billNo");
        rule.setOperator(FilterOperator.EQ);
        rule.setValue("SO-01");
        FilterExpression.Group group = new FilterExpression.Group();
        group.setLogic(FilterExpression.Logic.AND);
        group.setChildren(List.of(rule));

        Long taskId = apiService.submitDatasetTask(exporter, overLimitCmd.toBuilder().filter(group).build());
        assertThat(taskId).isEqualTo(9001L);

        ArgumentCaptor<TaskSubmitCommandDTO> submitCaptor = ArgumentCaptor.forClass(TaskSubmitCommandDTO.class);
        verify(taskService).submit(submitCaptor.capture());
        assertThat(submitCaptor.getValue().type().key()).isEqualTo("system:export-data");
        assertThat(submitCaptor.getValue().total()).isEqualTo(100);
        ExportDataTaskPayloadDTO submittedPayload = (ExportDataTaskPayloadDTO) submitCaptor.getValue().payload();
        assertThat(submittedPayload.timeRange()).containsExactly(
            Instant.parse("2026-11-30T16:00:00Z"),
            Instant.parse("2026-12-10T16:00:00Z"));

        // 同时执行的任务已达上限 3，不能再提交批量导出任务
        SysFileTemplate docTemplate = SysFileTemplate.builder()
            .businessModule("sales").businessType("order").templateType(FileTemplateType.DOCUMENT)
            .code("doc").locale("zh-CN").name("单据").fileFormat(FileFormat.HTML).status(CommonStatus.ENABLED.getCode())
            .config(ExportTemplateConfig.builder().build().toJson())
            .build();
        when(templateService.getEffectiveGroup(exporter, "doc", "zh-CN")).thenReturn(List.of(docTemplate));
        when(taskRepository.countActive(88L, 10L, TaskTypeSource.SYSTEM_EXPORT.getKey())).thenReturn(3L);

        assertThatThrownBy(() -> apiService.submit(exporter, ExportTaskCommandDTO.builder()
            .templateCode("doc")
            .formats(List.of(FileFormat.HTML))
            .outputMode(ExportOutputMode.EACH)
            .recordIds(List.of(1L))
            .build()))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("task.concurrent.limit"));

        // 提交单据任务时保存当前的分包限制和 PDF 合并页数上限
        when(taskRepository.countActive(88L, 10L, TaskTypeSource.SYSTEM_EXPORT.getKey())).thenReturn(2L);
        when(settingService.getExcelSetting(88L)).thenReturn(
            ExcelSetting.builder()
                .maxExportDocuments(4000)
                .zipPartMaxFiles(300)
                .zipPartMaxMb(200)
                .mergedPdfMaxPages(450)
                .maxConcurrent(3)
                .taskListDays(30)
                .build());
        TemplateSnapshotDTO docSnapshot = TemplateSnapshotDTO.builder()
            .businessModule("sales").businessType("order").code("doc").name("Packing").locale("en-US")
            .versions(Map.of(FileFormat.HTML, 1))
            .sources(Map.of(FileFormat.HTML, "<p>{{order.billNo}}</p>".getBytes(StandardCharsets.UTF_8)))
            .brand(Map.of("companyName", "Test", "footer", "")).custom(Map.of()).build();
        when(templateService.getEffectiveGroup(exporter, "doc", "en-US")).thenReturn(List.of(docTemplate));
        when(templateService.snapshot(eq(exporter), anyList(), eq(List.of(FileFormat.HTML)), eq("en-US"),
            any(), any())).thenReturn(docSnapshot);
        when(exporter.count(any())).thenReturn(5L);

        apiService.submit(exporter, ExportTaskCommandDTO.builder()
            .templateCode("doc")
            .locale("en-US")
            .formats(List.of(FileFormat.HTML))
            .outputMode(ExportOutputMode.EACH)
            .recordIds(List.of(1L))
            .build());

        ArgumentCaptor<TaskSubmitCommandDTO> docSubmitCaptor = ArgumentCaptor.forClass(TaskSubmitCommandDTO.class);
        verify(taskService, times(2)).submit(docSubmitCaptor.capture());
        assertThat(docSubmitCaptor.getValue().businessId()).isNull();
        ExportTaskPayloadDTO docPayload = (ExportTaskPayloadDTO) docSubmitCaptor.getValue().payload();
        assertThat(docPayload.locale()).isEqualTo("en-US");
        assertThat(docPayload.maxExportDocuments()).isEqualTo(4000);
        assertThat(docPayload.zipPartMaxFiles()).isEqualTo(300);
        assertThat(docPayload.zipPartMaxMb()).isEqualTo(200);
        assertThat(docPayload.mergedPdfMaxPages()).isEqualTo(450);

        // 预览时使用指定语言和水印，不设置打开密码
        TemplateSnapshotDTO pdfSnapshot = docSnapshot.toBuilder()
            .pdfSource(FileFormat.HTML).versions(Map.of(FileFormat.PDF, 1)).build();
        when(templateService.snapshot(eq(exporter), anyList(), eq(List.of(FileFormat.PDF)), eq("en-US"),
            any(), any())).thenReturn(pdfSnapshot);
        when(exporter.load(List.of(1L))).thenReturn(List.of(ExportTestOrder.of(1L)));
        byte[] rawPdf = "%PDF-1.4\nraw".getBytes(StandardCharsets.ISO_8859_1);
        when(gotenberg.convert(eq(FileFormat.HTML), any(), anyString(), anyString(), any(), eq(Locale.US)))
            .thenReturn(rawPdf);
        WatermarkDTO watermark = WatermarkDTO.builder().text("DRAFT").layout(WatermarkLayout.CENTER).angle(45).build();
        when(gotenberg.protect(rawPdf, watermark, null)).thenReturn(rawPdf);

        FileContentDTO previewResult = apiService.preview(exporter, ExportFileCommandDTO.builder()
            .templateCode("doc")
            .format(FileFormat.PDF)
            .recordId(1L)
            .locale("en-US")
            .watermark(watermark)
            .build());
        assertThat(previewResult.name()).isEqualTo("Packing-SO-01.pdf");
        verify(gotenberg).protect(rawPdf, watermark, null);
    }

    @Test
    void datasetWorkbookFillsCompanyNameAndKeepsSelectedColumnOrder() throws Exception {
        Exporter<ExportTestOrder> exporter = ExportTestOrder.exporter();
        when(exporter.listIds(any(), eq(DatasetExportGenerator.MAX_DATASET_ROWS + 1))).thenReturn(List.of(1L));
        SysFileTemplateService templates = mock(SysFileTemplateService.class);
        when(templates.datasetModel(eq(exporter), any())).thenReturn(Map.of("brand", Map.of("companyName", "演示商贸")));
        SysFileService files = mock(SysFileService.class);
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        when(files.createTaskResult(eq(301L), anyString(), any(InputStream.class))).thenAnswer(call -> {
            call.<InputStream>getArgument(2).transferTo(result);
            return SysFileVO.builder().id(302L).build();
        });
        ExportDataTaskHandler handler = new ExportDataTaskHandler(
            new ExporterRegistry(List.of(exporter)), files, templates,
            new DatasetExportGenerator(new TemplateRenderer(mock(GotenbergClient.class))),
            ExportTestOrder.modelBuilder(mock(SysDictApi.class)), FieldPermissionAuthorizer.ALLOW_ALL);

        ByteArrayOutputStream source = new ByteArrayOutputStream();
        try (var book = new XSSFWorkbook()) {
            var sheet = book.createSheet();
            sheet.createRow(0).createCell(0).setCellValue("{brand.companyName}");
            var row = sheet.createRow(1);
            row.createCell(0).setCellValue("{records.order.billNo}");
            row.createCell(1).setCellValue("{records.order.orgName}");
            row.createCell(2).setCellValue("{records.order.remark}");
            row.createCell(3).setCellValue("{records.order.status}");
            book.write(source);
        }
        ExportDataTaskPayloadDTO payload = ExportDataTaskPayloadDTO.builder()
            .templateId(501L).templateCode("orders").templateName("订单列表")
            .businessModule("sales").businessType("order").fileFormat(FileFormat.XLSX)
            .locale("zh-CN").timeZone("UTC").xlsxTemplate(source.toByteArray())
            .templateColumns(List.of(
                new ExportDatasetColumnDTO("order.billNo", "单号", "A", false, true, false),
                new ExportDatasetColumnDTO("order.orgName", "组织", "B", true, true, false),
                new ExportDatasetColumnDTO("order.remark", "备注", "C", true, true, false),
                new ExportDatasetColumnDTO("order.status", "状态", "D", true, true, false)))
            .columns(List.of("order.billNo", "order.status", "order.remark"))
            .build();
        TaskExecutionDTO task = TaskExecutionDTO.builder().id(301L).payload(JsonUtils.toJson(payload)).build();
        handler.handle(task, progress());
        try (var book = new XSSFWorkbook(new ByteArrayInputStream(result.toByteArray()))) {
            var sheet = book.getSheetAt(0);
            assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("演示商贸");
            assertThat(sheet.getRow(1).getCell(0).getStringCellValue()).isEqualTo("SO-01");
            assertThat(sheet.getRow(1).getCell(1).getStringCellValue()).isEqualTo("DRAFT");
            assertThat(sheet.getRow(1).getCell(2).getStringCellValue()).isEqualTo("中文验收");
            assertThat(sheet.getRow(1).getLastCellNum()).isEqualTo((short) 3);
        }
    }

    @Test
    void csvOnlyTranslatesSelectedFieldsOncePerBatch() {
        SysDictApi dict = mock(SysDictApi.class);
        var builder = ExportTestOrder.modelBuilder(dict);
        var exporter = ExportTestOrder.exporter();
        var ids = List.of(1L, 2L);
        ZoneId zone = ZoneId.of("UTC");
        var bills = builder.buildRecords(exporter, ids, zone, Locale.US, Set.of("order.billNo"));

        assertThat(bills.getFirst().model()).isEqualTo(Map.of("order", Map.of("billNo", "SO-01")));
        verify(dict, never()).getLabel(anyString(), anyString(), any(Locale.class));
        when(dict.getLabel("sales_bill_type", "STANDARD", Locale.US)).thenReturn("Standard");
        var types = builder.buildRecords(exporter, ids, zone, Locale.US, Set.of("order.billType"));
        assertThat(types.getLast().model()).isEqualTo(Map.of("order", Map.of("billType", "Standard")));
        verify(dict).getLabel("sales_bill_type", "STANDARD", Locale.US);
    }

    @Test
    void exportDataTaskHandlerStreamsCsvAndWritesTaskResultFile() throws Exception {
        Exporter<ExportTestOrder> exporter = ExportTestOrder.exporter();
        when(exporter.datasetPermission()).thenReturn("sls:order:export-data");
        when(exporter.listIds(any(), eq(DatasetExportGenerator.MAX_DATASET_ROWS + 1)))
            .thenReturn(List.of(2L, 1L))
            .thenReturn(List.of())
            .thenReturn(Collections.nCopies(DatasetExportGenerator.MAX_DATASET_ROWS + 1, 1L))
            .thenThrow(BizException.i18n("export.range.invalid"));
        when(exporter.load(anyList())).thenAnswer(call -> call.<List<Long>>getArgument(0).stream()
            .map(ExportTestOrder::of).toList());

        SysFileService files = mock(SysFileService.class);
        List<byte[]> csvBytes = new ArrayList<>();
        when(files.createTaskResult(eq(301L), anyString(), any(InputStream.class))).thenAnswer(call -> {
            csvBytes.add(call.<InputStream>getArgument(2).readAllBytes());
            return SysFileVO.builder().id(302L).build();
        });

        DatasetExportGenerator datasetGenerator = new DatasetExportGenerator(
            new TemplateRenderer(mock(GotenbergClient.class)));
        ExportDataTaskHandler handler = new ExportDataTaskHandler(
            new ExporterRegistry(List.of(exporter)),
            files,
            mock(SysFileTemplateService.class),
            datasetGenerator,
            ExportTestOrder.modelBuilder(mock(SysDictApi.class)), FieldPermissionAuthorizer.ALLOW_ALL);

        ExportDataTaskPayloadDTO payload = ExportDataTaskPayloadDTO.builder()
            .templateId(501L)
            .templateCode("order-csv")
            .templateName("订单数据")
            .businessModule("sales")
            .businessType("order")
            .fileFormat(FileFormat.CSV)
            .formats(List.of(FileFormat.CSV))
            .locale("zh-CN")
            .timeZone("UTC")
            .templateColumns(List.of(
                ExportDatasetColumnDTO.builder().key("order.billNo").header("单据号").optional(false).locked(true).build(),
                ExportDatasetColumnDTO.builder().key("order.remark").header("备注").optional(true).locked(false).build()))
            .columns(List.of("order.billNo", "order.remark"))
            .build();

        TaskExecutionDTO task = TaskExecutionDTO.builder().id(301L).payload(JsonUtils.toJson(payload)).build();
        assertThat(handler.requiredPermission(task)).isEqualTo("sls:order:export-data");
        assertThat(handler.type().key()).isEqualTo("system:export-data");
        assertThat(handler.submitLogKey()).isNull();
        assertThat(handler.finishLogKey()).isNull();

        TaskOutcomeDTO outcome = handler.handle(task, progress());
        assertThat(outcome.resultFileId()).isEqualTo(302L);
        String content = new String(csvBytes.getFirst(), StandardCharsets.UTF_8);
        assertThat(content).contains("单据号,备注").contains("SO-02,").contains("SO-01,");
        verify(files).createTaskResult(eq(301L), eq("订单数据.csv"), any(InputStream.class));
        verify(exporter).listIds(any(), eq(DatasetExportGenerator.MAX_DATASET_ROWS + 1));

        // 没有匹配记录仍输出表头，超限无论由导出器还是任务发现都拒绝写文件
        handler.handle(task, progress());
        assertThat(new String(csvBytes.getLast(), StandardCharsets.UTF_8)).endsWith("单据号,备注\r\n");
        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(() -> handler.handle(task, progress()))
                .isInstanceOfSatisfying(BizException.class,
                    ex -> assertThat(ex.getMessageKey()).isEqualTo("export.data.rows.exceeded"));
        }
        assertThat(csvBytes).hasSize(2);
        verify(exporter, never()).count(any());
    }

    /**
     * 模拟任务进度，直接执行传入的回调
     *
     * @return {@link TaskProgress} 任务进度
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static TaskProgress progress() {
        var progress = mock(TaskProgress.class);
        when(progress.asInitiator(any())).thenAnswer(invocation -> invocation.<Supplier<?>>getArgument(0).get());
        when(progress.publish(any())).thenAnswer(
            invocation -> invocation.<Supplier<TaskOutcomeDTO>>getArgument(0).get());
        return progress;
    }

    /**
     * 验证多语言示例、字典翻译和字段标签的测试 VO
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static final class LocalizedOrderVO {

        /**
         * 单号
         */
        @ExportColumn
        private final String billNo;

        /**
         * 单据类型（带字典与国际化的标签键）
         */
        @ExportColumn(dict = "sales_bill_type", label = "sales.order.export.billType")
        private final String billType;

        /**
         * 备注中的联系电话
         */
        @Sensitive(type = SensitiveType.PHONE)
        @ExportColumn
        private final String remark;

        /**
         * 构造轻量导出测试 VO
         *
         * @param billNo   单号
         * @param billType 单据类型编码
         * @param remark   备注文本
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        public LocalizedOrderVO(String billNo, String billType, String remark) {
            this.billNo = billNo;
            this.billType = billType;
            this.remark = remark;
        }

        /**
         * 获取单号
         *
         * @return {@link String} 单号
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        public String getBillNo() {
            return billNo;
        }

        /**
         * 获取单据类型
         *
         * @return {@link String} 单据类型编码
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        public String getBillType() {
            return billType;
        }

        /**
         * 获取备注
         *
         * @return {@link String} 备注
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        public String getRemark() {
            return remark;
        }
    }
}
