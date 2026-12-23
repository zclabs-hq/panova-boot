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
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.FileNameUtils;
import cn.zclabs.panova.common.util.LocaleUtils;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.api.enums.TaskTypeSource;
import cn.zclabs.panova.modules.system.api.imports.ImportRejectedException;
import cn.zclabs.panova.modules.system.api.imports.dto.ImportErrorDTO;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportContext;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportResult;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportSourceFile;
import cn.zclabs.panova.modules.system.api.imports.spi.Importer;
import cn.zclabs.panova.modules.system.api.task.TaskCancelledException;
import cn.zclabs.panova.modules.system.api.task.dto.TaskExecutionDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskOutcomeDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskResultFileDTO;
import cn.zclabs.panova.modules.system.api.task.spi.TaskHandler;
import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;
import cn.zclabs.panova.modules.system.api.task.spi.TaskType;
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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/**
 * 统一数据导入后台任务处理器
 * <p>
 * 以发起人身份调用 {@link Importer#handle(ImportContext, TaskProgress)}，整批校验通过后再复核权限并写入
 * 校验失败时生成错误清单，能定位到行的 XLSX 错误还会标在原件副本中
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-19
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class ImportTaskHandler implements TaskHandler {

    /**
     * 任务详情直接返回的错误条数上限，完整清单可下载
     */
    private static final int MAX_INLINE_ERRORS = 100;

    /**
     * 任务未关联模板名称时，错误文件名使用的默认前缀
     */
    private static final String DEFAULT_ERROR_FILE_BASE = "import";

    private final ImporterRegistry importerRegistry;

    private final SysTaskRepository sysTaskRepository;

    private final SysFileService sysFileService;
    private final SysFileTemplateService sysFileTemplateService;

    private final ImportErrorFileWriter importErrorFileWriter;

    private final MessageSource messageSource;
    private final TransactionTemplate transactionTemplate;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    @Override
    public TaskType type() {
        return TaskType.of(TaskTypeSource.SYSTEM_IMPORT);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    @Override
    public boolean runAsInitiator() {
        return true;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    @Override
    public String submitLogKey() {
        return "system.operation.import.submit";
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    @Override
    public String finishLogKey() {
        return "system.operation.import.finish";
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    @Override
    public String requiredPermission(TaskExecutionDTO task) {
        if (task == null || StringUtils.isBlank(task.payload())) {
            return null;
        }
        try {
            ImportTaskPayloadDTO payload = task.payloadAs(ImportTaskPayloadDTO.class);
            if (payload == null) {
                return null;
            }
            return importerRegistry.find(payload.businessModule(), payload.businessType())
                .map(Importer::importPermission)
                .orElse(null);
        } catch (RuntimeException ex) {
            log.warn("读取导入任务权限标识失败, taskId={}", task.id(), ex);
            return null;
        }
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    @Override
    public Long sourceFileId(TaskExecutionDTO task) {
        if (task == null || StringUtils.isBlank(task.payload())) {
            return null;
        }
        try {
            ImportTaskPayloadDTO payload = task.payloadAs(ImportTaskPayloadDTO.class);
            return payload == null ? null : payload.firstSourceId();
        } catch (RuntimeException ex) {
            log.warn("读取导入任务源文件 ID 失败, taskId={}", task.id(), ex);
            return null;
        }
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    @Override
    public TaskOutcomeDTO handle(TaskExecutionDTO task, TaskProgress progress) {
        ImportTaskPayloadDTO payload = task.payloadAs(ImportTaskPayloadDTO.class);
        Locale effectiveLocale = determineLocale(payload);
        return I18nUtils.callWithLocale(effectiveLocale, () -> executeAndPublish(task, progress, payload, effectiveLocale));
    }

    /**
     * 按发起人的语言设置执行导入校验、写入数据并保存任务结果
     *
     * @param task            待执行任务
     * @param progress        任务进度报告器
     * @param payload         导入任务负载
     * @param effectiveLocale 目标语言环境
     * @return {@link TaskOutcomeDTO} 执行结果或失败清单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private TaskOutcomeDTO executeAndPublish(
        TaskExecutionDTO task,
        TaskProgress progress,
        ImportTaskPayloadDTO payload,
        Locale effectiveLocale
    ) {
        String templateName = DEFAULT_ERROR_FILE_BASE;
        int headerRow = ImportTemplateConfig.DEFAULT_HEADER_ROW;
        List<ImportSourceFile> loadedFiles = List.of();

        List<ImportErrorDTO> failureErrors;
        try {
            // 1. 排队期间模板可能已修改，执行前再次核对导入用途
            Importer importer = importerRegistry.require(payload.businessModule(), payload.businessType());
            SysFileTemplate template = sysFileTemplateService.requireImportTemplateById(
                task.tenantId(), payload.templateId());
            if (StringUtils.isNotBlank(template.getName())) {
                templateName = template.getName();
            }
            ImportTemplateConfig config = ImportTemplateConfig.parse(template.getConfig());
            headerRow = config.effectiveHeaderRow();

            if (!Objects.equals(payload.purpose(), config.purpose())
                || importerRegistry.findPurpose(payload.businessModule(), payload.businessType(), payload.purpose())
                .isEmpty()) {
                throw BizException.i18n("import.purpose.invalid");
            }

            // 2. 把本批所有文件交给同一个导入器，避免部分文件先写入
            loadedFiles = loadSourceFiles(task.tenantId(), payload);
            ImportContext context = buildContext(task, payload, importer, config, effectiveLocale, loadedFiles, progress);
            ImportResult outcome = importer.handle(context, progress);
            List<ImportErrorDTO> errors = outcome == null ? List.of() : outcome.errors();

            // 3. 成功时记录实际写入行数，失败时保留完整错误清单供下载
            if (ObjectUtils.isEmpty(errors)) {
                int written = outcome == null ? 0 : Math.max(0, outcome.written());
                if (written > 0 && sysTaskRepository != null) {
                    sysTaskRepository.recordTotal(task.id(), written);
                }
                progress.update(written, 0);
                Map<String, Object> successResult = new LinkedHashMap<>();
                successResult.put("written", written);
                successResult.put("failed", 0);
                successResult.put("errors", List.of());
                return TaskOutcomeDTO.builder().result(successResult).build();
            }

            failureErrors = errors;
        } catch (TaskCancelledException ex) {
            throw ex;
        } catch (ImportRejectedException ex) {
            failureErrors = extractRejectedErrors(ex, effectiveLocale);
        } catch (BizException ex) {
            if ("task.initiator.invalid".equals(ex.getMessageKey())) {
                throw ex;
            }
            failureErrors = List.of(
                ImportErrorDTO.builder().reason(formatBizException(ex, effectiveLocale)).build()
            );
        } catch (RuntimeException ex) {
            log.error("导入任务执行异常, taskId={}", task.id(), ex);
            failureErrors = List.of(
                ImportErrorDTO.builder().reason(message(effectiveLocale, "import.execution.failed")).build()
            );
        }

        return publishFailureOutcome(
            task,
            progress,
            effectiveLocale,
            templateName,
            headerRow,
            loadedFiles,
            failureErrors
        );
    }

    /**
     * 读取本次任务保存的所有源文件信息，导入器按需打开文件流
     *
     * @param tenantId 租户 ID
     * @param payload  任务参数负载
     * @return {@link List} 导入源文件列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private List<ImportSourceFile> loadSourceFiles(Long tenantId, ImportTaskPayloadDTO payload) {
        List<Long> sourceIds = payload == null ? List.of() : payload.sourceIds();
        if (ObjectUtils.isEmpty(sourceIds)) {
            throw ImportRejectedException.ofKey("import.file.empty");
        }
        List<ImportSourceFile> files = new ArrayList<>(sourceIds.size());
        for (Long fileId : sourceIds) {
            SysFile meta = DataScopeContextHolder.callUnscoped(() -> sysFileService.getInternalFile(fileId, tenantId));
            if (meta == null) {
                throw ImportRejectedException.ofKey("import.input.invalid");
            }
            files.add(new StoredImportSourceFile(meta, sysFileService));
        }
        return List.copyOf(files);
    }

    /**
     * 构建导入上下文，整批写入前复核发起人权限，写入时将任务 ID 记入操作日志
     *
     * @param task        任务执行信息
     * @param payload     任务参数负载
     * @param importer    业务导入器
     * @param config      当前模板配置
     * @param locale      目标语言环境
     * @param sourceFiles 源文件清单
     * @param progress    任务进度控制器
     * @return {@link ImportContext} 导入执行上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private ImportContext buildContext(
        TaskExecutionDTO task,
        ImportTaskPayloadDTO payload,
        Importer importer,
        ImportTemplateConfig config,
        Locale locale,
        List<ImportSourceFile> sourceFiles,
        TaskProgress progress
    ) {
        return new ImportContext() {
            @Override
            public Long taskId() {
                return task.id();
            }

            @Override
            public Long tenantId() {
                return task.tenantId();
            }

            @Override
            public Long operatorId() {
                return task.ownerId();
            }

            @Override
            public Locale locale() {
                return locale;
            }

            @Override
            public Long templateId() {
                return payload.templateId();
            }

            @Override
            public String purpose() {
                return payload.purpose();
            }

            @Override
            public int headerRow() {
                return config.effectiveHeaderRow();
            }

            @Override
            public Integer maxRows() {
                return config.maxRows();
            }

            @Override
            public List<ImportSourceFile> files() {
                return sourceFiles;
            }

            @Override
            public Long businessId() {
                return payload.businessId();
            }

            @Override
            public String businessNo() {
                return payload.businessNo();
            }

            @Override
            public String remark() {
                return payload.remark();
            }

            @Override
            public Map<String, Object> extra() {
                return payload.extra();
            }

            @Override
            public void writeAtomically(Runnable action) {
                progress.asInitiator(() -> {
                    StpUtil.checkPermission(importer.importPermission());
                    OperationLogRecorder.callWithTask(task.id(), () -> {
                        transactionTemplate.execute(status -> {
                            action.run();
                            return null;
                        });
                        return null;
                    });
                    return null;
                });
            }
        };
    }

    /**
     * 保存完整错误清单和带标注的 XLSX 副本，任务详情只保留前 {@code MAX_INLINE_ERRORS} 条错误
     *
     * @param task         任务执行信息
     * @param progress     任务进度控制器
     * @param locale       目标语言环境
     * @param templateName 模板名称
     * @param headerRow    表头行号，从 1 开始
     * @param sourceFiles  上传源文件清单
     * @param errors       完整错误明细列表
     * @return {@link TaskOutcomeDTO} 包含错误摘要和可下载文件清单的任务结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private TaskOutcomeDTO publishFailureOutcome(
        TaskExecutionDTO task,
        TaskProgress progress,
        Locale locale,
        String templateName,
        int headerRow,
        List<ImportSourceFile> sourceFiles,
        List<ImportErrorDTO> errors
    ) {
        // 1. 更新失败数量，生成错误清单和标有错误的 XLSX 副本
        progress.update(0, errors.size());

        byte[] genericBytes = importErrorFileWriter.writeGenericErrors(errors, locale);
        String genericName = importErrorFileWriter.genericFileName(templateName, locale);
        List<PendingErrorFile> annotatedFiles = buildAnnotatedXlsxFiles(sourceFiles, headerRow, errors, locale);

        // 2. 任务详情只保留前 MAX_INLINE_ERRORS 条错误，完整清单和标注文件全部保存
        List<ImportErrorDTO> inlineErrors = errors.size() > MAX_INLINE_ERRORS
            ? List.copyOf(errors.subList(0, MAX_INLINE_ERRORS))
            : List.copyOf(errors);

        return progress.publish(() -> {
            TaskResultFileDTO genericFile = storeErrorFile(task.id(), genericName, genericBytes);
            List<TaskResultFileDTO> resultFiles = new ArrayList<>(1 + annotatedFiles.size());
            resultFiles.add(genericFile);

            for (PendingErrorFile pending : annotatedFiles) {
                resultFiles.add(storeErrorFile(task.id(), pending.name(), pending.bytes()));
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("written", 0);
            result.put("failed", errors.size());
            result.put("errorFileId", String.valueOf(genericFile.fileId()));
            result.put("errorFileName", genericFile.name());
            result.put("errors", inlineErrors);
            result.put("files", resultFiles);
            return TaskOutcomeDTO.builder()
                .result(result)
                .resultFileId(genericFile.fileId())
                .build();
        });
    }

    /**
     * 保存错误清单或标注文件，存储服务未返回文件大小时取实际字节数
     *
     * @param taskId 导入任务 ID
     * @param name   文件名
     * @param bytes  文件内容
     * @return {@link TaskResultFileDTO} 任务结果中的文件信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private TaskResultFileDTO storeErrorFile(Long taskId, String name, byte[] bytes) {
        SysFileVO stored = DataScopeContextHolder.callUnscoped(() ->
            sysFileService.createTaskResult(taskId, name, new ByteArrayInputStream(bytes)));
        return TaskResultFileDTO.builder()
            .fileId(stored.getId())
            .name(stored.getOriginalName())
            .size(Objects.requireNonNullElse(stored.getSizeBytes(), (long) bytes.length))
            .build();
    }

    /**
     * 仅为有行级错误的 XLSX 文件生成副本，在副本中标红出错行
     *
     * @param sourceFiles 源文件列表
     * @param headerRow   表头行号，从 1 开始
     * @param errors      完整错误列表
     * @param locale      目标语言环境
     * @return {@link List} 等待保存的 XLSX 标注文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private List<PendingErrorFile> buildAnnotatedXlsxFiles(
        List<ImportSourceFile> sourceFiles,
        int headerRow,
        List<ImportErrorDTO> errors,
        Locale locale
    ) {
        // 1. 检查能否将错误定位到具体行
        if (ObjectUtils.isEmpty(sourceFiles)) {
            return List.of();
        }
        List<PendingErrorFile> generated = new ArrayList<>();
        // 2. 按源文件汇总行级错误，为有错误的 XLSX 文件生成标注副本
        if (importErrorFileWriter.hasRowErrors(errors)) {
            boolean singleSource = sourceFiles.size() == 1;
            for (ImportSourceFile src : sourceFiles) {
                if (!"xlsx".equalsIgnoreCase(src.extension())) {
                    continue;
                }
                List<ImportErrorDTO> matchedRowErrors = errors.stream()
                    .filter(error -> error != null && error.row() != null && error.row() >= 1)
                    .filter(error -> Objects.equals(error.file(), src.originalName())
                        || (singleSource && StringUtils.isBlank(error.file())))
                    .toList();
                if (matchedRowErrors.isEmpty()) {
                    continue;
                }
                try (InputStream stream = src.openStream()) {
                    byte[] originalBytes = stream.readAllBytes();
                    byte[] annotatedBytes = importErrorFileWriter.annotateXlsx(
                        originalBytes, headerRow, matchedRowErrors, locale
                    );
                    generated.add(new PendingErrorFile(
                        importErrorFileWriter.annotatedFileName(src.originalName(), locale),
                        annotatedBytes
                    ));
                } catch (IOException | RuntimeException ex) {
                    log.warn("生成 XLSX 原件错误标注失败, file={}", src.originalName(), ex);
                }
            }
        }
        return generated;
    }

    /**
     * 从 {@link ImportRejectedException} 提取错误明细，只有消息键时按整批错误处理
     *
     * @param ex     整批拒绝异常
     * @param locale 目标语言环境
     * @return {@link List} 非空错误明细列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private List<ImportErrorDTO> extractRejectedErrors(ImportRejectedException ex, Locale locale) {
        if (ObjectUtils.isNotEmpty(ex.getErrors())) {
            return ex.getErrors();
        }
        String key = StringUtils.defaultIfBlank(ex.getMessageKey(), "import.write.failed");
        String reason = message(locale, key, ex.getMessageArgs());
        return List.of(ImportErrorDTO.builder().reason(reason).build());
    }

    /**
     * 按发起人语言环境翻译 {@link BizException}
     *
     * @param ex     业务异常
     * @param locale 目标语言环境
     * @return {@link String} 本地化错误原因
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private String formatBizException(BizException ex, Locale locale) {
        String key = StringUtils.defaultIfBlank(ex.getMessageKey(), ex.getResultCode().getMessageKey());
        return message(locale, key, ex.getMessageArgs());
    }

    /**
     * 读取国际化文案，找不到时回退到消息键本身
     *
     * @param locale 目标语言环境
     * @param key    消息键
     * @param args   格式化参数
     * @return {@link String} 本地化文案
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private String message(Locale locale, String key, Object... args) {
        return messageSource.getMessage(key, args, key, locale);
    }

    /**
     * 确定执行任务时使用的语言环境
     *
     * @param payload 任务参数负载
     * @return {@link Locale} 归一化语言环境
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static Locale determineLocale(ImportTaskPayloadDTO payload) {
        Locale base = (payload != null && StringUtils.isNotBlank(payload.locale()))
            ? LocaleUtils.parse(payload.locale())
            : LocaleContextHolder.getLocale();
        return LocaleUtils.normalize(base);
    }

    /**
     * 待保存的错误文件信息
     *
     * @param name  目标文件名
     * @param bytes 文件字节内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record PendingErrorFile(String name, byte[] bytes) {
    }

    /**
     * 基于 {@link SysFile} 元数据的导入源文件适配器
     *
     * @param meta           系统文件元数据
     * @param sysFileService 文件读取服务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record StoredImportSourceFile(SysFile meta, SysFileService sysFileService) implements ImportSourceFile {

        @Override
        public Long fileId() {
            return meta.getId();
        }

        @Override
        public String originalName() {
            return meta.getOriginalName();
        }

        @Override
        public String extension() {
            return StringUtils.isNotBlank(meta.getExtension())
                ? meta.getExtension().trim().toLowerCase(Locale.ROOT)
                : FileNameUtils.extension(meta.getOriginalName());
        }

        @Override
        public long sizeBytes() {
            return Objects.requireNonNullElse(meta.getSizeBytes(), 0L);
        }

        @Override
        public InputStream openStream() {
            return DataScopeContextHolder.callUnscoped(() -> sysFileService.openInternal(meta).stream());
        }
    }
}
