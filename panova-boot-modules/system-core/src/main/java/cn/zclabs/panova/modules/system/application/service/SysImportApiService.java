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

package cn.zclabs.panova.modules.system.application.service;

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.FileNameUtils;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.common.util.LocaleUtils;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.ImportScope;
import cn.zclabs.panova.modules.system.api.enums.TaskTypeSource;
import cn.zclabs.panova.modules.system.api.imports.SysImportApi;
import cn.zclabs.panova.modules.system.api.imports.dto.ImportSubmitCommandDTO;
import cn.zclabs.panova.modules.system.api.imports.dto.ImportUploadDTO;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportPurpose;
import cn.zclabs.panova.modules.system.api.imports.spi.Importer;
import cn.zclabs.panova.modules.system.api.task.dto.TaskSubmitCommandDTO;
import cn.zclabs.panova.modules.system.api.task.spi.TaskType;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileUploadDTO;
import cn.zclabs.panova.modules.system.application.dto.imports.ImportTaskPayloadDTO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileVO;
import cn.zclabs.panova.modules.system.domain.constants.SystemFileTypes;
import cn.zclabs.panova.modules.system.domain.entity.SysFileTemplate;
import cn.zclabs.panova.modules.system.domain.repository.SysTaskRepository;
import cn.zclabs.panova.modules.system.domain.setting.ExcelSetting;
import cn.zclabs.panova.modules.system.domain.setting.FileUploadSetting;
import cn.zclabs.panova.modules.system.domain.valueobject.ImportTemplateConfig;
import cn.zclabs.panova.modules.system.infrastructure.imports.FileSignatureValidator;
import cn.zclabs.panova.modules.system.infrastructure.imports.ImporterRegistry;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 提交导入任务
 * <p>
 * 校验导入权限、模板用途、目标单据和上传文件，再按工作区设置检查发起人的并发任务数
 * 保存上传原件并关联后台任务，单据导入启用存档时再将原件复制到单据附件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-19
 */
@Service
@RequiredArgsConstructor
public class SysImportApiService implements SysImportApi {

    /**
     * 复制文件流时使用的缓冲区大小（字节）
     */
    private static final int COPY_BUFFER_SIZE = 8192;

    private final ImporterRegistry importerRegistry;

    private final SysTaskRepository sysTaskRepository;

    private final SysFileService sysFileService;
    private final SysFileTemplateService sysFileTemplateService;
    private final SysSettingValueService sysSettingValueService;
    private final SysTaskService sysTaskService;

    private final FileSignatureValidator fileSignatureValidator;

    private final MessageSource messageSource;

    /**
     * 接收控制器传入的多个上传文件，提交一次导入任务
     *
     * @param command 导入提交指令
     * @param files   上传的 Multipart 文件列表
     * @return {@link Long} 导入任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public Long submitMultipart(ImportSubmitCommandDTO command, List<MultipartFile> files) {
        if (ObjectUtils.isEmpty(files)) {
            throw BizException.i18n("import.file.empty");
        }
        List<UploadInput> inputs = files.stream()
            .filter(Objects::nonNull)
            .map(file -> new UploadInput(file.getOriginalFilename(), file.getSize(), file::getInputStream))
            .toList();
        return submitUploads(command, inputs);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public Long submit(ImportSubmitCommandDTO command, List<ImportUploadDTO> files) {
        if (ObjectUtils.isEmpty(files)) {
            throw BizException.i18n("import.file.empty");
        }
        List<UploadInput> inputs = files.stream()
            .filter(Objects::nonNull)
            .map(file -> new UploadInput(file.fileName(), file.sizeBytes(), file::input))
            .toList();
        return submitUploads(command, inputs);
    }

    /**
     * 校验并保存本批文件，将所有原件关联到同一个导入任务
     *
     * @param command 导入提交指令
     * @param inputs  待上传的文件列表
     * @return {@link Long} 后台导入任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private Long submitUploads(ImportSubmitCommandDTO command, List<UploadInput> inputs) {
        if (command == null || command.templateId() == null) {
            throw BizException.i18n("import.template.invalid");
        }
        Long tenantId = UserContextHolder.tenantId();
        SysFileTemplate template = sysFileTemplateService.requireImportTemplateById(tenantId, command.templateId());
        ImportTemplateConfig config = ImportTemplateConfig.parse(template.getConfig());
        Importer importer = importerRegistry.require(template.getBusinessModule(), template.getBusinessType());

        // 1. 先检查导入权限，避免向未授权用户透露导入用途或单据是否存在
        StpUtil.checkPermission(importer.importPermission());

        // 2. 核对导入用途，按单据导入时在写权限范围内查询单据并取得单号
        ImportPurpose purpose = importerRegistry
            .findPurpose(template.getBusinessModule(), template.getBusinessType(), config.purpose())
            .orElseThrow(() -> BizException.i18n("import.purpose.invalid"));
        boolean isRecord = purpose.scope() == ImportScope.RECORD;
        if (isRecord && command.businessId() == null) {
            throw BizException.i18n("import.record.required");
        }
        Long businessId = isRecord ? command.businessId() : null;
        String businessNo = isRecord
            ? DataScopeContextHolder.callWithWriteRules(() -> importer.lookupRecord(businessId))
            : null;

        // 3. 校验文件数量、格式和大小，将上传内容写入临时文件，供签名校验和保存原件时复用
        if (ObjectUtils.isEmpty(inputs)) {
            throw BizException.i18n("import.file.empty");
        }
        Integer maxFiles = mergeMaxFiles(config.maxFiles(), purpose.maxFiles());
        if (maxFiles != null && inputs.size() > maxFiles) {
            throw BizException.i18n("import.file.count-exceeded", maxFiles);
        }

        FileUploadSetting uploadSetting = sysSettingValueService.getFileUploadSetting(tenantId);
        List<String> allowedExtensions = intersectAllowedExtensions(config, purpose, uploadSetting);
        if (allowedExtensions.isEmpty()) {
            throw BizException.i18n("import.template.invalid");
        }
        Locale locale = LocaleUtils.normalize(LocaleContextHolder.getLocale());
        String allowedDisplay = formatExtensionList(allowedExtensions, locale);
        int maxFileMb = config.effectiveMaxFileMb();
        long maxBytes = DataSize.ofMegabytes(maxFileMb).toBytes();

        List<SpilledUpload> prepared = new ArrayList<>(inputs.size());
        try {
            for (UploadInput input : inputs) {
                SpilledUpload spilled = prepareAndValidateFile(
                    input,
                    allowedExtensions,
                    allowedDisplay,
                    maxFileMb,
                    maxBytes
                );
                prepared.add(spilled);
            }

            // 4. 加锁检查当前用户在本工作区的导入任务数
            TaskType taskType = TaskType.of(TaskTypeSource.SYSTEM_IMPORT);
            assertConcurrencyAllowed(tenantId, taskType);

            // 5. 先保存所有原件，再用原件 ID 创建任务，最后将任务 ID 写回文件记录
            List<SysFileVO> storedFiles = new ArrayList<>(prepared.size());
            List<Long> sourceIds = new ArrayList<>(prepared.size());
            for (SpilledUpload item : prepared) {
                SysFileVO stored = storeOriginalFile(item);
                storedFiles.add(stored);
                sourceIds.add(stored.getId());
            }

            ImportTaskPayloadDTO payload = ImportTaskPayloadDTO.builder()
                .templateId(template.getId())
                .businessModule(importer.businessModule())
                .businessType(importer.businessType())
                .purpose(purpose.code())
                .businessId(businessId)
                .businessNo(businessNo)
                .sourceIds(sourceIds)
                .remark(command.remark())
                .extra(command.extra())
                .locale(locale.toLanguageTag())
                .timeZone(UserContextHolder.zoneId().getId())
                .build();

            String taskBusinessNo = isRecord
                ? businessNo
                : (storedFiles.size() == 1 ? storedFiles.getFirst().getOriginalName() : template.getName());
            TaskSubmitCommandDTO.TaskSubmitCommandDTOBuilder taskBuilder = TaskSubmitCommandDTO.builder()
                .type(taskType)
                .businessNo(taskBusinessNo)
                .payload(payload);
            if (isRecord) {
                taskBuilder.businessModule(importer.businessModule())
                    .businessType(importer.businessType())
                    .businessId(businessId);
            }
            Long taskId = sysTaskService.submit(taskBuilder.build());
            for (SysFileVO stored : storedFiles) {
                DataScopeContextHolder.runUnscoped(() -> sysFileService.bind(
                    stored.getId(), SystemFileTypes.TASK_RESULT, taskId, stored.getOriginalName(), stored.getVersion()
                ));
            }

            // 6. 单据导入启用存档时，另存一份原件到单据附件
            if (isRecord && FlagUtils.isTrue(template.getArchiveFile())) {
                archiveToRecord(prepared, importer, businessId, businessNo);
            }
            return taskId;
        } finally {
            cleanupTempFiles(prepared);
        }
    }

    /**
     * 模板和用途都限制文件数时取较小值
     *
     * @param templateMax 模板限制，可为空
     * @param purposeMax  用途限制，可为空
     * @return {@link Integer} 生效的最大文件数限制，均为不限时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static Integer mergeMaxFiles(Integer templateMax, Integer purposeMax) {
        if (templateMax != null && purposeMax != null) {
            return Math.min(templateMax, purposeMax);
        }
        return ObjectUtils.getIfNull(templateMax, purposeMax);
    }

    /**
     * 只允许模板、导入用途和平台上传白名单都支持的文件格式
     *
     * @param config        模板配置
     * @param purpose       导入用途定义
     * @param uploadSetting 系统上传白名单设置
     * @return {@link List} 允许上传的小写扩展名列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static List<String> intersectAllowedExtensions(
        ImportTemplateConfig config,
        ImportPurpose purpose,
        FileUploadSetting uploadSetting
    ) {
        Set<String> purposeExtensions = Objects.requireNonNullElseGet(purpose.supportedFormats(), List::<FileFormat>of)
            .stream()
            .map(fmt -> fmt.extension().toLowerCase(Locale.ROOT))
            .collect(Collectors.toSet());
        Set<String> uploadWhitelist = Objects.requireNonNullElseGet(uploadSetting.allowedExtensions(), List::<String>of)
            .stream()
            .filter(StringUtils::isNotBlank)
            .map(ext -> ext.trim().toLowerCase(Locale.ROOT))
            .collect(Collectors.toSet());
        return config.effectiveAllowedFormats().stream()
            .map(fmt -> fmt.extension().toLowerCase(Locale.ROOT))
            .filter(purposeExtensions::contains)
            .filter(uploadWhitelist::contains)
            .distinct()
            .toList();
    }

    /**
     * 核对扩展名和文件大小，写入临时文件后校验文件签名
     *
     * @param input             上传文件描述符
     * @param allowedExtensions 允许的小写扩展名列表
     * @param allowedDisplay    错误提示中的格式列表文本
     * @param maxFileMb         单文件大小上限（MiB）
     * @param maxBytes          单文件字节上限
     * @return {@link SpilledUpload} 暂存文件及其原始文件名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private SpilledUpload prepareAndValidateFile(
        UploadInput input,
        List<String> allowedExtensions,
        String allowedDisplay,
        int maxFileMb,
        long maxBytes
    ) {
        // 1. 清理原始文件名，检查扩展名是否允许上传
        String fileName = FileNameUtils.baseName(input.fileName()).trim();
        if (StringUtils.isBlank(fileName)) {
            throw BizException.i18n("import.file.empty");
        }
        String extension = FileNameUtils.extension(fileName);
        if (StringUtils.isBlank(extension) || !allowedExtensions.contains(extension)) {
            throw BizException.i18n("import.file.format-invalid", fileName, allowedDisplay);
        }
        // 2. 检查声明的文件大小，将内容写入临时文件
        if (input.declaredSize() == 0L) {
            throw BizException.i18n("import.file.empty");
        }
        if (input.declaredSize() > maxBytes) {
            throw BizException.i18n("import.file.size-exceeded", fileName, maxFileMb);
        }

        // 3. 检查文件签名是否与扩展名相符
        Path tempFile = spillToTempFile(input, fileName, maxFileMb, maxBytes);
        try (InputStream signatureStream = Files.newInputStream(tempFile)) {
            fileSignatureValidator.validate(fileName, extension, signatureStream);
            return new SpilledUpload(fileName, tempFile);
        } catch (BizException ex) {
            deleteQuietly(tempFile);
            throw ex;
        } catch (IOException ex) {
            deleteQuietly(tempFile);
            throw BizException.i18n("import.signature.invalid", fileName);
        }
    }

    /**
     * 边写入临时文件边统计字节数，防止上传方低报文件大小
     *
     * @param input     待上传的文件
     * @param fileName  文件名
     * @param maxFileMb 大小上限（MiB）
     * @param maxBytes  字节上限
     * @return {@link Path} 临时文件路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private Path spillToTempFile(UploadInput input, String fileName, int maxFileMb, long maxBytes) {
        Path tempFile;
        try {
            tempFile = Files.createTempFile("panova-import-", ".tmp");
        } catch (IOException ex) {
            throw BizException.i18n("import.input.invalid");
        }

        long total = 0L;
        byte[] buffer = new byte[COPY_BUFFER_SIZE];
        try (InputStream in = input.streamSupplier().open();
             OutputStream out = Files.newOutputStream(tempFile)) {
            if (in == null) {
                deleteQuietly(tempFile);
                throw BizException.i18n("import.file.empty");
            }
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) {
                    deleteQuietly(tempFile);
                    throw BizException.i18n("import.file.size-exceeded", fileName, maxFileMb);
                }
                out.write(buffer, 0, read);
            }
        } catch (BizException ex) {
            deleteQuietly(tempFile);
            throw ex;
        } catch (IOException ex) {
            deleteQuietly(tempFile);
            throw BizException.i18n("import.input.invalid");
        }

        if (total == 0L) {
            deleteQuietly(tempFile);
            throw BizException.i18n("import.file.empty");
        }
        return tempFile;
    }

    /**
     * 对同一工作区、同一用户的导入请求加锁，防止并发提交超过限额
     *
     * @param tenantId 租户 ID
     * @param type     导入任务类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-19
     */
    private void assertConcurrencyAllowed(Long tenantId, TaskType type) {
        Long userId = UserContextHolder.userId();
        ExcelSetting settings = sysSettingValueService.getExcelSetting(tenantId);
        sysTaskRepository.lockSubmissions(tenantId, userId, type.key());
        if (sysTaskRepository.countActive(tenantId, userId, type.key()) >= settings.maxConcurrent()) {
            throw BizException.i18n("task.concurrent.limit", String.valueOf(settings.maxConcurrent()));
        }
    }

    /**
     * 保存上传的原件，暂不关联 taskId
     *
     * @param upload 暂存上传项
     * @return {@link SysFileVO} 已保存的文件记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private SysFileVO storeOriginalFile(SpilledUpload upload) {
        try (InputStream stream = Files.newInputStream(upload.tempFile())) {
            SysFileUploadDTO dto = SysFileUploadDTO.builder().name(upload.fileName()).build();
            return DataScopeContextHolder.callUnscoped(() -> sysFileService.create(dto, stream));
        } catch (IOException ex) {
            throw BizException.i18n("import.input.invalid");
        }
    }

    /**
     * 按单据导入且启用存档时，将全部原件保存为对应单据的附件
     *
     * @param uploads    已校验原件列表
     * @param importer   业务导入器
     * @param businessId 单据 ID
     * @param businessNo 单据编号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private void archiveToRecord(List<SpilledUpload> uploads, Importer importer, Long businessId, String businessNo) {
        for (SpilledUpload upload : uploads) {
            SysFileUploadDTO archive = SysFileUploadDTO.builder()
                .name(upload.fileName())
                .businessModule(importer.businessModule())
                .businessType(importer.businessType())
                .businessId(businessId)
                .businessNo(businessNo)
                .build();
            try (InputStream stream = Files.newInputStream(upload.tempFile())) {
                DataScopeContextHolder.callUnscoped(() -> sysFileService.create(archive, stream));
            } catch (IOException ex) {
                throw BizException.i18n("import.input.invalid");
            }
        }
    }

    /**
     * 将允许的格式拼成错误提示中显示的文本
     *
     * @param extensions 小写扩展名列表
     * @param locale     请求语言环境
     * @return {@link String} 按当前语言拼接的格式列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private String formatExtensionList(List<String> extensions, Locale locale) {
        String separator = messageSource.getMessage("import.list.separator", null, "、", locale);
        return extensions.stream()
            .map(ext -> ext.toUpperCase(Locale.ROOT))
            .collect(Collectors.joining(separator));
    }

    /**
     * 清理本次上传产生的临时文件
     *
     * @param spilled 待清理临时文件列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private void cleanupTempFiles(List<SpilledUpload> spilled) {
        for (SpilledUpload upload : spilled) {
            deleteQuietly(upload.tempFile());
        }
    }

    /**
     * 删除临时文件，忽略清理时的 I/O 异常
     *
     * @param path 临时文件路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static void deleteQuietly(Path path) {
        if (path != null) {
            try {
                Files.deleteIfExists(path);
            } catch (IOException ignored) {
                // 临时文件清理失败不覆盖业务异常
            }
        }
    }

    /**
     * 用同一套参数接收 Multipart 上传文件和业务模块传入的文件流
     *
     * @param fileName       原始文件名
     * @param declaredSize   声明大小
     * @param streamSupplier 打开输入流的函数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record UploadInput(String fileName, long declaredSize, StreamOpener streamSupplier) {
    }

    /**
     * 暂存文件的原始名称和临时路径
     *
     * @param fileName 清洗后的原始文件名
     * @param tempFile 临时文件路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record SpilledUpload(String fileName, Path tempFile) {
    }

    /**
     * 可抛出 {@link IOException} 的输入流提供函数
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @FunctionalInterface
    private interface StreamOpener {

        /**
         * 打开输入流
         *
         * @return {@link InputStream} 文件流
         * @throws IOException 打开失败
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        InputStream open() throws IOException;
    }
}
