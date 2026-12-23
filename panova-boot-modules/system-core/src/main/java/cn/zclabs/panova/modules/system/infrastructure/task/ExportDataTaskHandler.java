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

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.util.LocaleUtils;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.TaskTypeSource;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportDatasetColumnDTO;
import cn.zclabs.panova.modules.system.api.exports.spi.Exporter;
import cn.zclabs.panova.modules.system.api.task.dto.TaskExecutionDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskOutcomeDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskResultFileDTO;
import cn.zclabs.panova.modules.system.api.task.spi.TaskHandler;
import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;
import cn.zclabs.panova.modules.system.api.task.spi.TaskType;
import cn.zclabs.panova.modules.system.application.dto.exports.ExportDataTaskPayloadDTO;
import cn.zclabs.panova.modules.system.application.service.SysFileService;
import cn.zclabs.panova.modules.system.application.service.SysFileTemplateService;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import cn.zclabs.panova.modules.system.infrastructure.exports.DatasetExportGenerator;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExportModelBuilder;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExportModelBuilder.ExportRecord;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExporterRegistry;
import cn.zclabs.panova.modules.system.infrastructure.template.TemplateRenderer;
import com.google.common.collect.Lists;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * 按数据模板异步导出所选列，分批查询并流式写入 XLSX 或 CSV 文件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Component
@RequiredArgsConstructor
public class ExportDataTaskHandler implements TaskHandler {

    /**
     * 每批从业务导出器读取的记录数
     */
    private static final int LOAD_BATCH_SIZE = 500;

    private final ExporterRegistry exporterRegistry;

    private final SysFileService sysFileService;
    private final SysFileTemplateService sysFileTemplateService;

    private final DatasetExportGenerator datasetExportGenerator;
    private final ExportModelBuilder exportModelBuilder;

    private final FieldPermissionAuthorizer fieldPermissionAuthorizer;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    public TaskType type() {
        return TaskType.of(TaskTypeSource.SYSTEM_EXPORT_DATA);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    public boolean runAsInitiator() {
        return true;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    public String requiredPermission(TaskExecutionDTO task) {
        return exporterOf(task.payloadAs(ExportDataTaskPayloadDTO.class)).datasetPermission();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    public void checkResultAccess(TaskExecutionDTO task) {
        exporterOf(task.payloadAs(ExportDataTaskPayloadDTO.class));
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    public TaskOutcomeDTO handle(TaskExecutionDTO task, TaskProgress progress) {
        ExportDataTaskPayloadDTO payload = task.payloadAs(ExportDataTaskPayloadDTO.class);
        Exporter<?> exporter = exporterOf(payload);
        Locale docLocale = LocaleUtils.parse(payload.locale());
        ZoneId zone = TimeZones.zoneOrDefault(payload.timeZone());

        List<ExportDatasetColumnDTO> selectedColumns = DatasetExportGenerator.validateAndOrderColumns(
            payload.templateColumns(), payload.columns());
        Map<String, Object> query = buildQuery(payload);

        return I18nUtils.callWithLocale(docLocale,
            () -> runDataExport(task, progress, payload, exporter, selectedColumns, query, zone, docLocale));
    }

    /**
     * 按指定语言流式生成数据文件并保存任务结果
     *
     * @param task            待执行任务
     * @param progress        任务进度报告器
     * @param payload         数据导出任务负载
     * @param exporter        业务导出器
     * @param selectedColumns 已通过校验的选中列，按导出顺序排列
     * @param query           合并时间范围和列表条件的查询参数
     * @param zone            导出请求时区
     * @param docLocale       目标文档语言
     * @return {@link TaskOutcomeDTO} 导出结果文件描述
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private TaskOutcomeDTO runDataExport(TaskExecutionDTO task, TaskProgress progress, ExportDataTaskPayloadDTO payload,
                                         Exporter<?> exporter, List<ExportDatasetColumnDTO> selectedColumns,
                                         Map<String, Object> query, ZoneId zone, Locale docLocale) {
        Path directory = null;
        try {
            // 1. 按发起人的当前权限校验列、读取 ID 和标签，明细另按批次核验
            progress.heartbeat();
            var inputData = progress.asInitiator(() -> fieldPermissionAuthorizer.inBatch(() -> {
                sysFileTemplateService.assertVisibleExportColumns(exporter, selectedColumns);
                List<Long> ids = loadMatchingIds(exporter, query);
                Map<String, Object> model = payload.fileFormat() == FileFormat.XLSX
                    ? sysFileTemplateService.datasetModel(exporter, docLocale) : Map.of();
                return new DatasetInput(ids, model);
            }));

            // 2. 分批读取明细并写入临时文件
            directory = Files.createTempDirectory("panova-export-data-");
            String filename = TemplateRenderer.productName(
                payload.templateName(), payload.templateCode(), payload.fileFormat().extension());
            Path product = Path.of(directory.toString(), filename);
            AtomicInteger processed = new AtomicInteger();
            // XLSX 的公式和模板可能引用未勾选列，只有 CSV 可以按选中路径裁剪
            Set<String> paths = payload.fileFormat() == FileFormat.CSV
                ? selectedColumns.stream().map(ExportDatasetColumnDTO::key).collect(Collectors.toSet()) : Set.of();
            Iterator<List<Map<String, Object>>> batches = recordBatches(
                exporter, inputData.ids(), zone, docLocale, progress, processed, paths);

            try (var output = new BufferedOutputStream(Files.newOutputStream(product))) {
                datasetExportGenerator.generate(payload.fileFormat(), payload.xlsxTemplate(),
                    payload.templateColumns(), selectedColumns, inputData.model(), batches, output);
            }

            // 3. 保存导出文件，将统计结果和文件清单写入任务结果
            progress.heartbeat();
            long fileSize = Files.size(product);
            try (var input = Files.newInputStream(product)) {
                return progress.publish(() -> {
                    SysFileVO stored = sysFileService.createTaskResult(task.id(), filename, input);
                    TaskResultFileDTO fileItem = TaskResultFileDTO.builder()
                        .fileId(stored.getId())
                        .name(filename)
                        .size(fileSize)
                        .range(null)
                        .build();
                    Map<String, Object> result = new LinkedHashMap<>();
                    result.put("succeeded", processed.get());
                    result.put("failed", 0);
                    result.put("fileName", filename);
                    result.put("files", List.of(fileItem));
                    result.put("templateId", payload.templateId());
                    result.put("templateCode", payload.templateCode());
                    return TaskOutcomeDTO.builder()
                        .resultFileId(stored.getId())
                        .result(result)
                        .build();
                });
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        } finally {
            FileSystemUtils.deleteRecursively(directory == null ? null : directory.toFile());
        }
    }

    /**
     * 查询符合条件的记录 ID，超过 1,000,000 条时拒绝导出
     *
     * @param exporter 业务导出器
     * @param query    组合查询参数
     * @return {@link List} 有序业务记录 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static List<Long> loadMatchingIds(Exporter<?> exporter, Map<String, Object> query) {
        try {
            // 有些导出器到达上限就停止取数，多取一条才能识别超限
            List<Long> ids = exporter.listIds(query, DatasetExportGenerator.MAX_DATASET_ROWS + 1);
            if (ids.size() > DatasetExportGenerator.MAX_DATASET_ROWS) {
                throw BizException.i18n("export.data.rows.exceeded");
            }
            return ids;
        } catch (BizException ex) {
            if ("export.range.invalid".equals(ex.getMessageKey())) {
                throw BizException.i18n("export.data.rows.exceeded");
            }
            throw ex;
        }
    }

    /**
     * 合并时间范围和高级筛选条件，生成导出器的查询参数
     *
     * @param payload 数据导出任务参数
     * @return {@link Map} 导出器查询参数映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static Map<String, Object> buildQuery(ExportDataTaskPayloadDTO payload) {
        Map<String, Object> query = new LinkedHashMap<>();
        if (payload.filter() != null) {
            query.put("filter", payload.filter());
        }
        if (ObjectUtils.isNotEmpty(payload.timeRange())) {
            String field = StringUtils.defaultIfBlank(payload.timeField(), "createdAt");
            query.put(field, payload.timeRange());
        }
        return query;
    }

    /**
     * 分批读取记录，按文档语言翻译字典值，按发起人的时区转换时间
     *
     * @param exporter  业务导出器
     * @param ids       匹配的主键列表
     * @param zone      发起人时区
     * @param docLocale 目标文档语言
     * @param progress  进度回调
     * @param processed 累计导出行数计数器
     * @param paths     选中的列路径，空集表示全部可见列
     * @return {@link Iterator} 每批记录模型列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private Iterator<List<Map<String, Object>>> recordBatches(Exporter<?> exporter, List<Long> ids, ZoneId zone,
                                                              Locale docLocale, TaskProgress progress,
                                                              AtomicInteger processed, Set<String> paths) {
        Iterator<List<Long>> pages = Lists.partition(ids, LOAD_BATCH_SIZE).iterator();
        return new Iterator<>() {
            @Override
            public boolean hasNext() {
                return pages.hasNext();
            }

            @Override
            public List<Map<String, Object>> next() {
                progress.heartbeat();
                List<Long> batchIds = pages.next();
                var records = progress.asInitiator(
                    () -> exportModelBuilder.buildRecords(exporter, batchIds, zone, docLocale, paths));
                int totalDone = processed.addAndGet(records.size());
                progress.update(totalDone, 0);
                return records.stream().map(ExportRecord::model).toList();
            }
        };
    }

    /**
     * 从发起人工作区读取的数据导出参数
     *
     * @param ids   按业务顺序排列的记录 ID
     * @param model XLSX 模板所需的品牌与标签，CSV 为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private record DatasetInput(List<Long> ids, Map<String, Object> model) {
    }

    /**
     * 查找任务对应的业务导出器
     *
     * @param payload 数据导出任务参数
     * @return {@link Exporter} 业务导出器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private Exporter<?> exporterOf(ExportDataTaskPayloadDTO payload) {
        return exporterRegistry.require(payload.businessModule(), payload.businessType());
    }
}
