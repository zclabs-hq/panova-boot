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

package cn.zclabs.panova.modules.system.infrastructure.exports;

import com.google.common.collect.Lists;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.modules.system.api.dict.SysDictApi;
import cn.zclabs.panova.modules.system.api.enums.ExportOutputMode;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.task.dto.TaskExecutionDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskOutcomeDTO;
import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;
import cn.zclabs.panova.modules.system.application.dto.exports.ExportTaskPayloadDTO;
import cn.zclabs.panova.modules.system.application.dto.template.TemplateSnapshotDTO;
import cn.zclabs.panova.modules.system.application.service.SysFileService;
import cn.zclabs.panova.modules.system.application.service.SysFileTemplateService;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import cn.zclabs.panova.modules.system.domain.repository.SysTaskRepository;
import cn.zclabs.panova.modules.system.infrastructure.task.ExportTaskHandler;
import cn.zclabs.panova.modules.system.infrastructure.template.TemplateRenderer;
import org.apache.fesod.sheet.FesodSheet;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.core.io.ClassPathResource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 列表方式的导出：字段按 VO 声明转换，XLSX 分批填充且保持请求顺序，列表行下方有内容的模板被拒，存档日志显示模板名称
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-27
 */
class ExportListWorkbookTest {

    /** 订单列表样例模板，与 panova-site 提供下载的样例相同 */
    private static final String ORDER_LIST = "file-templates-test/order-list.xlsx";

    /** 字典替身，单据类型显示中文名称 */
    private final SysDictApi dict = mock(SysDictApi.class);

    /** 被测字段转换 */
    private final ExportModelBuilder builder = ExportTestOrder.modelBuilder(dict);

    @Test
    void columnsComeFromTheVoAndValuesFollowDictAndTimeZone() {
        when(dict.getLabel("sales_bill_type", "STANDARD")).thenReturn("标准订单");
        var exporter = ExportTestOrder.exporter();
        when(exporter.example()).thenReturn(ExportTestOrder.of(12L));

        assertThat(builder.variables(exporter))
            .containsEntry("order.billNo", String.class)
            .containsEntry("order.amount", BigDecimal.class)
            .containsEntry("order.createdAt", LocalDateTime.class)
            .doesNotContainKey("order.id");
        assertThat(builder.labels(exporter, Locale.US)).containsOnlyKeys("order.billType");
        @SuppressWarnings("unchecked")
        var order = (Map<String, Object>) builder.buildExample(exporter, ZoneId.of("Asia/Taipei"))
            .get("order");
        assertThat(order)
            .containsEntry("billType", "标准订单")
            .containsEntry("status", "DRAFT")
            .containsEntry("createdAt", LocalDateTime.parse("2026-11-19T00:30:00"))
            .containsEntry("amount", new BigDecimal("0.12"));
    }

    @Test
    void resultDownloadChecksReadabilityWithoutBuildingExportValues() {
        var exporter = ExportTestOrder.exporter();
        var handler = new ExportTaskHandler(null, null, new ExporterRegistry(List.of(exporter)), null, null,
            null, null, null, new StaticMessageSource());
        var ids = List.of(3L, 1L);
        var payload = ExportTaskPayloadDTO.builder()
            .template(TemplateSnapshotDTO.builder().businessModule("sales").businessType("order").build())
            .recordIds(ids)
            .build();
        var task = TaskExecutionDTO.builder().payload(JsonUtils.toJson(payload)).build();

        assertThatNoException().isThrownBy(() -> handler.checkResultAccess(task));

        when(exporter.load(ids)).thenReturn(List.of(ExportTestOrder.of(3L)));
        assertThatThrownBy(() -> handler.checkResultAccess(task)).isInstanceOfSatisfying(BizException.class,
            error -> assertThat(error.getMessageKey()).isEqualTo("common.row.not-accessible"));
    }

    @Test
    void listWorkbookIsFilledInBatchesInTheRequestedOrder() throws Exception {
        when(dict.getLabel("sales_bill_type", "STANDARD", Locale.SIMPLIFIED_CHINESE)).thenReturn("标准订单");
        var exporter = ExportTestOrder.exporter();
        List<Long> ids = LongStream.rangeClosed(1, 1203).map(id -> 1204 - id).boxed().toList();
        Iterator<List<Long>> pages = Lists.partition(ids, 500).iterator();
        ZoneId zone = ZoneId.of("Asia/Taipei");
        Iterator<List<Map<String, Object>>> batches = new Iterator<>() {
            @Override
            public boolean hasNext() {
                return pages.hasNext();
            }

            @Override
            public List<Map<String, Object>> next() {
                return builder.buildRecords(exporter, pages.next(), zone, Locale.SIMPLIFIED_CHINESE).stream()
                    .map(ExportModelBuilder.ExportRecord::model)
                    .toList();
            }
        };

        var output = new ByteArrayOutputStream();
        new TemplateRenderer(null).fillWorkbookInBatches(
            new ClassPathResource(ORDER_LIST).getContentAsByteArray(),
            Map.of("brand", Map.of("companyName", "样张贸易", "footer", "", "logoDataUri", ""), "custom", Map.of()),
            SysFileTemplateService.RECORDS_FIELD,
            batches,
            output);

        List<Map<Integer, String>> rows = FesodSheet.read(new ByteArrayInputStream(output.toByteArray()))
            .sheet(0).headRowNumber(0).doReadSync();
        assertThat(rows.getFirst().get(0)).isEqualTo("样张贸易");
        var data = rows.subList(3, rows.size());
        assertThat(data).hasSize(ids.size());
        assertThat(data.getFirst()).containsEntry(0, "SO-1203").containsEntry(3, "标准订单");
        assertThat(data.getLast()).containsEntry(0, "SO-01");
        assertThat(data.stream().map(row -> row.get(0)).toList())
            .containsExactlyElementsOf(ids.stream().map("SO-%02d"::formatted).toList());
        assertThat(new BigDecimal(data.get(1).get(4))).isEqualByComparingTo("12.02");
    }

    @Test
    void contentBelowTheListRowIsRejected() throws Exception {
        assertThatNoException().isThrownBy(() -> TemplateRenderer.assertListRowLast(
            new ClassPathResource(ORDER_LIST).getContentAsByteArray(), "records"));

        var output = new ByteArrayOutputStream();
        FesodSheet.write(output).sheet("Orders").doWrite(List.of(
            List.of("单号"), List.of("{records.order.billNo}"), List.of("合计")));
        assertThatThrownBy(() -> TemplateRenderer.assertListRowLast(output.toByteArray(), "records"))
            .isInstanceOfSatisfying(BizException.class,
                error -> assertThat(error.getMessageKey()).isEqualTo("file.template.list-row.not-last"));
    }

    @Test
    void archivedExportLogsTheTemplateNameAndFallsBackToTheCode() throws Exception {
        assertThat(archivedLogArgument("订单列表")).isEqualTo("订单列表");
        assertThat(archivedLogArgument(" ")).isEqualTo("order-list");
    }

    /**
     * 按开启存档的列表模板导出两张订单，返回每条记录导出日志的文案参数
     *
     * @param templateName 快照中的模板名称
     * @return {@link Object} 日志文案参数，两条记录相同
     * @throws Exception 模板读取失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    private Object archivedLogArgument(String templateName) throws Exception {
        var files = mock(SysFileService.class);
        when(files.createTaskResult(eq(93L), anyString(), any(InputStream.class)))
            .thenReturn(SysFileVO.builder().id(94L).build());
        var operationLog = mock(OperationLogRecorder.class);
        var entry = mock(OperationLogRecorder.Builder.class);
        when(operationLog.export(any(), any())).thenReturn(entry);
        var handler = new ExportTaskHandler(mock(SysTaskRepository.class), files,
            new ExporterRegistry(List.of(ExportTestOrder.exporter())), new TemplateRenderer(null), null,
            mock(SecretCipher.class), builder, operationLog, new StaticMessageSource());
        var payload = ExportTaskPayloadDTO.builder()
            .template(TemplateSnapshotDTO.builder()
                .businessModule("sales").businessType("order").code("order-list").name(templateName)
                .archiveFile(true).versions(Map.of(FileFormat.HTML, 1))
                .sources(Map.of(FileFormat.HTML, "<p>{{order.billNo}}</p>".getBytes(StandardCharsets.UTF_8)))
                .brand(Map.of("companyName", "样张贸易", "footer", "", "logoDataUri", ""))
                .custom(Map.of())
                .build())
            .formats(List.of(FileFormat.HTML))
            .outputMode(ExportOutputMode.EACH)
            .recordIds(List.of(1L, 2L))
            .locale("zh-CN")
            .timeZone("Asia/Taipei")
            .build();

        handler.handle(TaskExecutionDTO.builder().id(93L).payload(JsonUtils.toJson(payload)).build(), progress());

        verify(operationLog).export(1L, "SO-01");
        verify(operationLog).export(2L, "SO-02");
        var argument = ArgumentCaptor.forClass(Object.class);
        verify(entry, times(2)).record(eq("system.operation.export.record"), argument.capture());
        assertThat(argument.getAllValues()).hasSize(2).containsOnly(argument.getValue());
        return argument.getValue();
    }

    /**
     * 按发起人身份执行时直接调用
     *
     * @return {@link TaskProgress} 任务进度
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    private static TaskProgress progress() {
        var progress = mock(TaskProgress.class);
        when(progress.asInitiator(any())).thenAnswer(invocation -> invocation.<Supplier<?>>getArgument(0).get());
        when(progress.publish(any())).thenAnswer(
            invocation -> invocation.<Supplier<TaskOutcomeDTO>>getArgument(0).get());
        return progress;
    }
}
