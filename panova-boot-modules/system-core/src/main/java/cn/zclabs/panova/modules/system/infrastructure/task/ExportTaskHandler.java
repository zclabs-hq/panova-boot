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

import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.LocaleUtils;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.modules.system.api.enums.ExportOutputMode;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.TaskTypeSource;
import cn.zclabs.panova.modules.system.api.exports.dto.WatermarkDTO;
import cn.zclabs.panova.modules.system.api.exports.spi.Exporter;
import cn.zclabs.panova.modules.system.api.task.TaskCancelledException;
import cn.zclabs.panova.modules.system.api.task.dto.TaskExecutionDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskOutcomeDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskResultFileDTO;
import cn.zclabs.panova.modules.system.api.task.spi.TaskHandler;
import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;
import cn.zclabs.panova.modules.system.api.task.spi.TaskType;
import cn.zclabs.panova.modules.system.application.dto.exports.ExportTaskPayloadDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileUploadDTO;
import cn.zclabs.panova.modules.system.application.dto.template.TemplateSnapshotDTO;
import cn.zclabs.panova.modules.system.application.service.SysFileService;
import cn.zclabs.panova.modules.system.application.service.SysFileTemplateService;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import cn.zclabs.panova.modules.system.domain.repository.SysTaskRepository;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExportArchiveWriter;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExportArchiveWriter.ArchivePart;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExportModelBuilder;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExportModelBuilder.ExportRecord;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExporterRegistry;
import cn.zclabs.panova.modules.system.infrastructure.template.GotenbergClient;
import cn.zclabs.panova.modules.system.infrastructure.template.PdfPageCounter;
import cn.zclabs.panova.modules.system.infrastructure.template.TemplateRenderer;
import com.google.common.collect.Lists;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.util.*;

/**
 * 分批导出单据并打包为 ZIP，合并 PDF 时若超出页数上限则改为逐张打包，开启存档后另存单据附件并记录操作日志
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-27
 */
@Component
@RequiredArgsConstructor
public class ExportTaskHandler implements TaskHandler {

    /**
     * ZIP 条目序号的最少位数
     */
    private static final int MIN_INDEX_WIDTH = 3;

    /**
     * 单据批量导出每批加载和写入的记录数
     */
    private static final int DOCUMENT_BATCH_SIZE = 100;

    /**
     * 权限复核查询的每批记录数
     */
    private static final int LOAD_BATCH_SIZE = 500;

    private final SysTaskRepository sysTaskRepository;

    private final SysFileService sysFileService;

    private final ExporterRegistry exporterRegistry;

    private final TemplateRenderer templateRenderer;
    private final GotenbergClient gotenbergClient;
    private final SecretCipher secretCipher;
    private final ExportModelBuilder exportModelBuilder;

    private final OperationLogRecorder operationLog;

    private final MessageSource messageSource;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    @Override
    public TaskType type() {
        return TaskType.of(TaskTypeSource.SYSTEM_EXPORT);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    @Override
    public boolean runAsInitiator() {
        return true;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    @Override
    public String requiredPermission(TaskExecutionDTO task) {
        return exporterOf(task.payloadAs(ExportTaskPayloadDTO.class)).exportPermission();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    @Override
    public TaskOutcomeDTO handle(TaskExecutionDTO task, TaskProgress progress) {
        ExportTaskPayloadDTO payload = selection(task);
        Locale docLocale = LocaleUtils.parse(StringUtils.defaultIfBlank(payload.locale(), payload.template().locale()));
        return I18nUtils.callWithLocale(docLocale, () -> runDocumentExport(task, progress, payload, docLocale));
    }

    /**
     * 按指定语言生成单据文件，按需保存附件并记录操作日志，最后提交任务结果
     *
     * @param task      待执行任务
     * @param progress  任务进度报告器
     * @param payload   导出任务负载
     * @param docLocale 目标文档语言
     * @return {@link TaskOutcomeDTO} 导出结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private TaskOutcomeDTO runDocumentExport(TaskExecutionDTO task, TaskProgress progress, ExportTaskPayloadDTO payload,
                                             Locale docLocale) {
        Path directory = null;
        try {
            directory = Files.createTempDirectory("panova-export-");
            List<RecordRef> exported = new ArrayList<>(payload.recordIds().size());
            GenerationOutcome outcome = generateSingles(directory, payload, docLocale, progress, exported);

            // 仅当任务仍在执行时，才上传导出文件并保存任务结果
            progress.heartbeat();
            return progress.publish(() -> publishOutcome(task.id(), payload, docLocale, outcome, exported));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        } finally {
            FileSystemUtils.deleteRecursively(directory == null ? null : directory.toFile());
        }
    }

    /**
     * 在同一事务中保存任务结果文件，并按模板设置为各张单据保存附件和操作日志
     *
     * @param taskId    任务 ID
     * @param payload   任务参数
     * @param docLocale 文档语言
     * @param outcome   临时目录生成的成品与存档清单
     * @param exported  已导出的业务记录列表
     * @return {@link TaskOutcomeDTO} 包含 {@code files[]} 与可选降级说明的任务结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private TaskOutcomeDTO publishOutcome(Long taskId, ExportTaskPayloadDTO payload, Locale docLocale,
                                          GenerationOutcome outcome, List<RecordRef> exported) {
        // 1. 上传所有分包或合并后的文件，记录任务文件清单
        List<TaskResultFileDTO> resultFiles = new ArrayList<>(outcome.files().size());
        for (OutputFile outputFile : outcome.files()) {
            try (var input = Files.newInputStream(outputFile.path())) {
                SysFileVO stored = sysFileService.createTaskResult(taskId, outputFile.name(), input);
                resultFiles.add(TaskResultFileDTO.builder()
                    .fileId(stored.getId())
                    .name(outputFile.name())
                    .size(outputFile.size())
                    .range(outputFile.range())
                    .build());
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        }

        // 2. 启用存档后，按单据保存附件并记录操作日志
        if (payload.template().archiveFile()) {
            archiveDocuments(payload.template(), outcome.archivedDocs());
            recordArchived(taskId, payload, exported);
        }

        // 3. 汇总导出数量和文件清单，合并 PDF 超限时附上分包原因
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("succeeded", exported.size());
        result.put("failed", 0);
        result.put("fileName", resultFiles.getFirst().name());
        result.put("files", resultFiles);
        result.put("recordIds", payload.recordIds());
        result.put("templateCode", payload.template().code());
        result.put("versions", payload.template().versions());
        if (outcome.downgraded()) {
            int maxPages = payload.effectiveMergedPdfMaxPages();
            result.put("downgraded", true);
            result.put("downgradeReason", messageSource.getMessage("export.pdf.merged.downgraded",
                new Object[]{maxPages},
                "Merged PDF exceeded %d pages limit and was split into individual files.".formatted(maxPages),
                docLocale));
        }

        return TaskOutcomeDTO.builder()
            .resultFileId(resultFiles.getFirst().fileId())
            .result(result)
            .build();
    }

    /**
     * 按筛选条件取得记录并保存清单，重试时沿用相同顺序
     *
     * @param task 当前任务
     * @return {@link ExportTaskPayloadDTO} 含有序记录 ID 的任务输入
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    private ExportTaskPayloadDTO selection(TaskExecutionDTO task) {
        ExportTaskPayloadDTO payload = task.payloadAs(ExportTaskPayloadDTO.class);
        int limit = payload.effectiveMaxExportDocuments();
        if (payload.recordIds() != null) {
            if (payload.recordIds().isEmpty() || payload.recordIds().size() > limit) {
                throw BizException.i18n("export.range.invalid");
            }
            return payload;
        }

        List<Long> ids = exporterOf(payload).listIds(payload.query(), limit);
        if (ids.isEmpty()) {
            throw BizException.i18n("export.range.invalid");
        }
        if (!sysTaskRepository.recordSelection(task.id(), ids)) {
            throw new TaskCancelledException(task.id());
        }
        return payload.toBuilder().recordIds(ids).build();
    }

    /**
     * 每批读取 100 张单据，合并 PDF 时累计页数，超出上限后将已生成和后续的 PDF 分别写入 ZIP
     *
     * @param directory 临时目录
     * @param payload   任务参数
     * @param docLocale 文档语言
     * @param progress  心跳、取消和发起人身份
     * @param exported  已导出的记录，存档与写日志时使用
     * @return {@link GenerationOutcome} 导出文件列表、是否因页数超限改为逐张打包，以及待存档的附件
     * @throws IOException 临时文件读写失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    private GenerationOutcome generateSingles(Path directory, ExportTaskPayloadDTO payload, Locale docLocale,
                                              TaskProgress progress, List<RecordRef> exported) throws IOException {
        // 1. 确定是否合并 PDF，并准备合并和存档所需的临时目录
        TemplateSnapshotDTO snapshot = payload.template();
        Exporter<?> exporter = exporterOf(payload);
        // 旧任务未保存标签，按发起人的权限补读一次
        if (snapshot.labels() == null) {
            snapshot = snapshot.toBuilder()
                .labels(progress.asInitiator(() -> exportModelBuilder.labels(exporter, docLocale)))
                .build();
        }
        ZoneId zone = ZoneId.of(payload.timeZone());
        boolean mergeRequested = payload.effectiveOutputMode() == ExportOutputMode.MERGED_PDF
            && payload.formats().equals(List.of(FileFormat.PDF));
        String password = password(payload);
        boolean archive = snapshot.archiveFile();
        String indexFormat = "%0" + Math.max(MIN_INDEX_WIDTH, String.valueOf(payload.recordIds().size()).length())
            + "d-%s";

        Path mergeDir = Path.of(directory.toString(), "merge-src");
        Path archiveDir = Path.of(directory.toString(), "archive-src");
        if (mergeRequested) {
            Files.createDirectories(mergeDir);
        }
        if (archive) {
            Files.createDirectories(archiveDir);
        }

        int maxMergedPages = payload.effectiveMergedPdfMaxPages();
        int cumulativePages = 0;
        boolean downgraded = false;
        int index = 0;
        List<PendingMergeDoc> pendingMergeDocs = new ArrayList<>();
        List<ArchivedDocFile> archivedDocs = new ArrayList<>();
        ExportArchiveWriter archiveWriter = mergeRequested ? null : newArchiveWriter(directory, snapshot, payload);

        try {
            // 2. 分批读取单据并逐张生成文件，合并 PDF 超出页数上限时改为逐张打包
            for (List<Long> ids : Lists.partition(payload.recordIds(), DOCUMENT_BATCH_SIZE)) {
                progress.heartbeat();
                var records = progress.asInitiator(
                    () -> exportModelBuilder.buildRecords(exporter, ids, zone, docLocale));
                for (ExportRecord record : records) {
                    progress.heartbeat();
                    var model = SysFileTemplateService.model(snapshot, record.model(), record.recordNo());
                    index++;
                    var originals = new EnumMap<FileFormat, byte[]>(FileFormat.class);

                    if (!mergeRequested) {
                        for (FileFormat format : payload.formats()) {
                            byte[] content = templateRenderer.renderFormat(format, snapshot, model, originals, docLocale);
                            if (format == FileFormat.PDF) {
                                content = gotenbergClient.protect(content, payload.watermark(), password);
                            }
                            String entryName = indexFormat.formatted(index,
                                TemplateRenderer.fileName(record.recordNo(), record.id(), format));
                            archiveWriter.addEntry(entryName, content, index);
                            if (archive) {
                                stageArchivedDoc(archiveDir, snapshot, record, format, index, content, archivedDocs);
                            }
                        }
                    } else {
                        byte[] rawPdf = templateRenderer.renderFormat(
                            FileFormat.PDF, snapshot, model, originals, docLocale);
                        cumulativePages += PdfPageCounter.countPages(rawPdf);
                        String entryName = indexFormat.formatted(index,
                            TemplateRenderer.fileName(record.recordNo(), record.id(), FileFormat.PDF));
                        if (!downgraded && cumulativePages > maxMergedPages) {
                            // 首次超限时先把暂存的 PDF 按原顺序写入 ZIP，再写入当前和后续单据
                            downgraded = true;
                            archiveWriter = newArchiveWriter(directory, snapshot, payload);
                            flushPendingMergeDocs(pendingMergeDocs, archiveWriter, archiveDir, snapshot, payload,
                                password, archive, archivedDocs);
                        }
                        if (!downgraded) {
                            Path rawPath = Path.of(mergeDir.toString(), "doc-%d.pdf".formatted(index));
                            Files.write(rawPath, rawPdf);
                            pendingMergeDocs.add(new PendingMergeDoc(index, record.id(), record.recordNo(), entryName,
                                rawPath));
                        } else {
                            byte[] protectedPdf = protectIfNeeded(rawPdf, payload.watermark(), password);
                            archiveWriter.addEntry(entryName, protectedPdf, index);
                            if (archive) {
                                stageArchivedDoc(archiveDir, snapshot, record, FileFormat.PDF, index, protectedPdf,
                                    archivedDocs);
                            }
                        }
                    }

                    exported.add(new RecordRef(record.id(), record.recordNo()));
                    progress.update(index, 0);
                }
            }

            // 3. 写完 ZIP 分包或合并 PDF，按需添加水印、加密并准备存档附件
            if (archiveWriter != null) {
                List<ArchivePart> parts = archiveWriter.finish();
                List<OutputFile> outputs = parts.stream()
                    .map(part -> new OutputFile(part.path(), part.name(), part.size(), part.range()))
                    .toList();
                return new GenerationOutcome(outputs, downgraded, List.copyOf(archivedDocs));
            }

            // 合并后的 PDF 按需加水印和加密，启用存档时仍为每张单据生成独立附件
            List<Path> rawPaths = pendingMergeDocs.stream().map(PendingMergeDoc::path).toList();
            byte[] mergedRaw = rawPaths.size() == 1
                ? Files.readAllBytes(rawPaths.getFirst())
                : gotenbergClient.merge(rawPaths);
            byte[] finalPdf = protectIfNeeded(mergedRaw, payload.watermark(), password);
            String productName = TemplateRenderer.productName(
                snapshot.name(), snapshot.code(), FileFormat.PDF.extension());
            Path product = Path.of(directory.toString(), productName);
            Files.write(product, finalPdf);

            if (archive) {
                boolean hasProtection = needsProtection(payload.watermark(), password);
                for (PendingMergeDoc doc : pendingMergeDocs) {
                    String attachmentName = TemplateRenderer.downloadName(
                        snapshot.name(), doc.recordNo(), doc.recordId(), FileFormat.PDF);
                    Path archivePath = doc.path();
                    if (hasProtection) {
                        byte[] protectedBytes = gotenbergClient.protect(
                            Files.readAllBytes(doc.path()), payload.watermark(), password);
                        archivePath = Path.of(archiveDir.toString(), "doc-%d-pdf".formatted(doc.seq()));
                        Files.write(archivePath, protectedBytes);
                    }
                    archivedDocs.add(new ArchivedDocFile(doc.recordId(), doc.recordNo(), attachmentName, archivePath));
                }
            }

            OutputFile mergedOutput = new OutputFile(product, productName, Files.size(product), null);
            return new GenerationOutcome(List.of(mergedOutput), false, List.copyOf(archivedDocs));
        } finally {
            if (archiveWriter != null) {
                archiveWriter.close();
            }
        }
    }

    /**
     * 按配置的文件数和大小上限创建 ZIP 分包写入器
     *
     * @param directory 临时目录
     * @param snapshot  模板快照
     * @param payload   任务参数
     * @return {@link ExportArchiveWriter} 分包写入器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static ExportArchiveWriter newArchiveWriter(Path directory, TemplateSnapshotDTO snapshot,
                                                        ExportTaskPayloadDTO payload) {
        return new ExportArchiveWriter(directory, snapshot.name(), snapshot.code(),
            payload.effectiveZipPartMaxFiles(), payload.effectiveZipPartMaxBytes());
    }

    /**
     * 合并页数超限后，按需为每份暂存的 PDF 加水印或设置密码，写入 ZIP 后清理临时文件
     *
     * @param pendingDocs   此前暂存的未加密 PDF 列表
     * @param archiveWriter 压缩包写入器
     * @param archiveDir    存档暂存目录
     * @param snapshot      模板快照
     * @param payload       任务参数
     * @param password      PDF 打开密码
     * @param archive       是否开启存档
     * @param archivedDocs  待存档附件列表
     * @throws IOException 读写文件失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private void flushPendingMergeDocs(List<PendingMergeDoc> pendingDocs, ExportArchiveWriter archiveWriter,
                                       Path archiveDir, TemplateSnapshotDTO snapshot, ExportTaskPayloadDTO payload,
                                       String password, boolean archive,
                                       List<ArchivedDocFile> archivedDocs) throws IOException {
        for (PendingMergeDoc doc : pendingDocs) {
            byte[] rawBytes = Files.readAllBytes(doc.path());
            Files.deleteIfExists(doc.path());
            byte[] protectedBytes = protectIfNeeded(rawBytes, payload.watermark(), password);
            archiveWriter.addEntry(doc.entryName(), protectedBytes, doc.seq());
            if (archive) {
                String attachmentName = TemplateRenderer.downloadName(
                    snapshot.name(), doc.recordNo(), doc.recordId(), FileFormat.PDF);
                Path archivePath = Path.of(archiveDir.toString(), "doc-%d-pdf".formatted(doc.seq()));
                Files.write(archivePath, protectedBytes);
                archivedDocs.add(new ArchivedDocFile(doc.recordId(), doc.recordNo(), attachmentName, archivePath));
            }
        }
        pendingDocs.clear();
    }

    /**
     * 暂存单张单据的导出文件，提交任务结果时在同一事务内将文件保存为单据附件
     *
     * @param archiveDir   存档暂存目录
     * @param snapshot     模板快照
     * @param record       导出记录
     * @param format       文件格式
     * @param docIndex     单据全局序号
     * @param content      文件字节
     * @param archivedDocs 待存档列表
     * @throws IOException 写入暂存文件失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static void stageArchivedDoc(Path archiveDir, TemplateSnapshotDTO snapshot, ExportRecord record,
                                         FileFormat format, int docIndex, byte[] content,
                                         List<ArchivedDocFile> archivedDocs) throws IOException {
        String attachmentName = TemplateRenderer.downloadName(
            snapshot.name(), record.recordNo(), record.id(), format);
        Path tempPath = Path.of(archiveDir.toString(), "doc-%d-%s".formatted(docIndex, format.extension()));
        Files.write(tempPath, content);
        archivedDocs.add(new ArchivedDocFile(record.id(), record.recordNo(), attachmentName, tempPath));
    }

    /**
     * 未设置水印和密码，或 Gotenberg 客户端不可用时，直接返回原 PDF
     *
     * @param pdf       PDF 字节
     * @param watermark 水印参数
     * @param password  打开密码
     * @return {@code byte[]} 处理后的 PDF 字节，无需处理时返回原内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private byte[] protectIfNeeded(byte[] pdf, WatermarkDTO watermark, String password) {
        if (!needsProtection(watermark, password) || gotenbergClient == null) {
            return pdf;
        }
        return gotenbergClient.protect(pdf, watermark, password);
    }

    /**
     * 判断是否需要对 PDF 执行水印或加密保护
     *
     * @param watermark 水印参数
     * @param password  打开密码
     * @return {@code boolean} 任一选项非空时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static boolean needsProtection(WatermarkDTO watermark, String password) {
        return (watermark != null && StringUtils.isNotBlank(watermark.text())) || StringUtils.isNotEmpty(password);
    }

    /**
     * 将导出文件逐份存入对应单据的附件，无需额外的附件上传权限
     *
     * @param snapshot     模板快照
     * @param archivedDocs 待存档的单据成品列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private void archiveDocuments(TemplateSnapshotDTO snapshot, List<ArchivedDocFile> archivedDocs) {
        if (archivedDocs.isEmpty()) {
            return;
        }
        DataScopeContextHolder.callUnscoped(() -> {
            for (ArchivedDocFile docFile : archivedDocs) {
                try (var stream = Files.newInputStream(docFile.tempPath())) {
                    SysFileUploadDTO upload = SysFileUploadDTO.builder()
                        .name(docFile.fileName())
                        .businessModule(snapshot.businessModule())
                        .businessType(snapshot.businessType())
                        .businessId(docFile.recordId())
                        .businessNo(docFile.recordNo())
                        .build();
                    sysFileService.create(upload, stream);
                } catch (IOException ex) {
                    throw new UncheckedIOException(ex);
                }
            }
            return null;
        });
    }

    /**
     * 模板开启存档时，为涉及的每条记录写一条导出日志，文案显示模板名称，名称为空时显示编码；日志在任务上下文中写入，自动带上任务 ID
     *
     * @param taskId   任务 ID
     * @param payload  任务参数
     * @param exported 已导出的记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    private void recordArchived(Long taskId, ExportTaskPayloadDTO payload, List<RecordRef> exported) {
        if (!payload.template().archiveFile()) {
            return;
        }
        String templateName = StringUtils.defaultIfBlank(payload.template().name(), payload.template().code());
        OperationLogRecorder.callWithTask(taskId, () -> {
            exported.forEach(record -> operationLog.export(record.id(), record.recordNo())
                .record("system.operation.export.record", templateName));
            return null;
        });
    }

    /**
     * 解密 PDF 打开密码
     *
     * @param payload 任务输入
     * @return {@link String} 密码，没有设置时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    private String password(ExportTaskPayloadDTO payload) {
        return payload.passwordCipher() == null ? null : secretCipher.decrypt(payload.passwordCipher());
    }

    /**
     * 任务所属业务的导出器
     *
     * @param payload 任务输入
     * @return {@link Exporter} 导出器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    private Exporter<?> exporterOf(ExportTaskPayloadDTO payload) {
        return exporterRegistry.require(payload.template().businessModule(), payload.template().businessType());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    @Override
    public void checkResultAccess(TaskExecutionDTO task) {
        ExportTaskPayloadDTO payload = task.payloadAs(ExportTaskPayloadDTO.class);
        Exporter<?> exporter = exporterOf(payload);
        if (payload.recordIds() != null) {
            Lists.partition(payload.recordIds(), LOAD_BATCH_SIZE)
                .forEach(ids -> ExportModelBuilder.loadById(exporter, ids));
        }
    }

    /**
     * 已导出的一条记录
     *
     * @param id       记录 ID
     * @param recordNo 单号，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    private record RecordRef(Long id, String recordNo) {
    }

    /**
     * 暂存待合并的单据 PDF 文件及元数据
     *
     * @param seq       单据序号，从 1 开始
     * @param recordId  单据 ID
     * @param recordNo  单据编号
     * @param entryName 降级打包时在 ZIP 中的条目名
     * @param path      临时未加密 PDF 文件路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record PendingMergeDoc(int seq, Long recordId, String recordNo, String entryName, Path path) {
    }

    /**
     * 待存为单据附件的导出文件信息
     *
     * @param recordId 业务记录 ID
     * @param recordNo 业务单号
     * @param fileName 存档附件名
     * @param tempPath 临时成品路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record ArchivedDocFile(Long recordId, String recordNo, String fileName, Path tempPath) {
    }

    /**
     * 临时目录中已生成的导出文件
     *
     * @param path  临时路径
     * @param name  成品文件名
     * @param size  字节大小
     * @param range 分包区间（单文件为空）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record OutputFile(Path path, String name, long size, String range) {
    }

    /**
     * 单据生成阶段的汇总结果
     *
     * @param files        要发布为任务结果的成品文件列表
     * @param downgraded   是否因超页上限由合并 PDF 降级为逐张打包
     * @param archivedDocs 开启存档时待存进单据附件的文件列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record GenerationOutcome(List<OutputFile> files, boolean downgraded, List<ArchivedDocFile> archivedDocs) {
    }
}
