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

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.LocaleUtils;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.enums.ExportOutputMode;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.TaskTypeSource;
import cn.zclabs.panova.modules.system.api.exports.SysExportApi;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportDataCommandDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportFileCommandDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportTaskCommandDTO;
import cn.zclabs.panova.modules.system.api.exports.spi.Exporter;
import cn.zclabs.panova.modules.system.api.file.dto.FileContentDTO;
import cn.zclabs.panova.modules.system.api.task.dto.TaskSubmitCommandDTO;
import cn.zclabs.panova.modules.system.api.task.spi.TaskType;
import cn.zclabs.panova.modules.system.application.dto.exports.ExportDataTaskPayloadDTO;
import cn.zclabs.panova.modules.system.application.dto.exports.ExportTaskPayloadDTO;
import cn.zclabs.panova.modules.system.application.dto.template.TemplateSnapshotDTO;
import cn.zclabs.panova.modules.system.domain.entity.SysFileTemplate;
import cn.zclabs.panova.modules.system.domain.repository.SysTaskRepository;
import cn.zclabs.panova.modules.system.domain.setting.ExcelSetting;
import cn.zclabs.panova.modules.system.domain.valueobject.DatasetTemplateConfig;
import cn.zclabs.panova.modules.system.domain.valueobject.ExportRange;
import cn.zclabs.panova.modules.system.infrastructure.exports.DatasetExportGenerator;
import cn.zclabs.panova.modules.system.infrastructure.exports.DatasetExportGenerator.HalfOpenTimeRange;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExportModelBuilder;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExportModelBuilder.ExportRecord;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExporterRegistry;
import cn.zclabs.panova.modules.system.infrastructure.task.ExportDataTaskHandler;
import cn.zclabs.panova.modules.system.infrastructure.template.GotenbergClient;
import cn.zclabs.panova.modules.system.infrastructure.template.TemplateRenderer;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.time.ZoneId;
import java.util.*;

/**
 * 业务接口校验权限后，按目标语言选择模板，生成单据预览或提交单据、数据导出任务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-27
 */
@Service
@RequiredArgsConstructor
public class SysExportApiService implements SysExportApi {

    private final ExporterRegistry exporterRegistry;

    private final SysTaskRepository sysTaskRepository;

    private final SysFileTemplateService sysFileTemplateService;
    private final SysSettingValueService sysSettingValueService;
    private final SysTaskService sysTaskService;

    private final ExportModelBuilder exportModelBuilder;
    private final GotenbergClient gotenbergClient;
    private final SecretCipher secretCipher;
    private final TemplateRenderer templateRenderer;

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    @Override
    public FileContentDTO preview(Exporter<?> exporter, ExportFileCommandDTO command) {
        exporterRegistry.require(exporter);
        String localeTag = LocaleUtils.normalizeTag(command.locale());
        Locale docLocale = LocaleUtils.parse(localeTag);
        List<SysFileTemplate> group = requireGroup(exporter, command.templateCode(), localeTag);
        if (command.format() == null || command.recordId() == null) {
            throw BizException.i18n("export.format.invalid");
        }
        FileFormat format = command.format();
        if (format == FileFormat.PDF) {
            GotenbergClient.validateWatermark(command.watermark());
        }

        ExportRecord record = exportModelBuilder.buildRecords(
            exporter, List.of(command.recordId()), UserContextHolder.zoneId(), docLocale).getFirst();
        TemplateSnapshotDTO snapshot = sysFileTemplateService.snapshot(
            exporter, group, List.of(format), localeTag, command.brand(), command.customFields());

        Map<String, Object> model = SysFileTemplateService.model(snapshot, record.model(), record.recordNo());
        byte[] bytes = templateRenderer.renderFormat(
            format, snapshot, model, new EnumMap<>(FileFormat.class), docLocale);
        if (format == FileFormat.PDF) {
            bytes = gotenbergClient.protect(bytes, command.watermark(), null);
        }

        String name = TemplateRenderer.downloadName(snapshot.name(), record.recordNo(), record.id(), format);
        return FileContentDTO.ofBytes(name, format.getMimeType(), bytes);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    @Override
    @BizTransactional
    public Long submit(Exporter<?> exporter, ExportTaskCommandDTO command) {
        // 1. 按编码和目标语言查找生效单据模板，核对格式、输出方式与水印角度
        exporterRegistry.require(exporter);
        String localeTag = LocaleUtils.normalizeTag(command.locale());
        List<SysFileTemplate> group = requireGroup(exporter, command.templateCode(), localeTag);
        List<FileFormat> formats = ObjectUtils.isEmpty(command.formats()) ? List.of()
            : command.formats().stream().filter(Objects::nonNull).distinct().toList();
        ExportOutputMode outputMode = Objects.requireNonNullElse(command.outputMode(), ExportOutputMode.EACH);
        boolean invalidMerged = outputMode == ExportOutputMode.MERGED_PDF && !formats.equals(List.of(FileFormat.PDF));
        if (formats.isEmpty() || invalidMerged) {
            throw BizException.i18n("export.format.invalid");
        }
        if (formats.contains(FileFormat.PDF)) {
            GotenbergClient.validateWatermark(command.watermark());
        }

        // 2. 核对导出范围和单据份数，再加锁检查当前用户的并发任务数
        ExcelSetting setting = sysSettingValueService.getExcelSetting(UserContextHolder.tenantId());
        int maxDocuments = setting.maxExportDocuments();
        ExportRange range = new ExportRange(command.recordIds(), command.query());
        long count = range.countWithinLimit(exporter::count, maxDocuments);

        TaskType type = TaskType.of(TaskTypeSource.SYSTEM_EXPORT);
        UserContext user = UserContextHolder.require();
        checkConcurrentQuota(user.userId(), type.key(), setting);

        // 3. 保存模板快照、分包限制和 PDF 合并页数上限，密码加密后随任务保存
        TemplateSnapshotDTO snapshot = sysFileTemplateService.snapshot(
            exporter, group, formats, localeTag, command.brand(), command.customFields());
        String passwordCipher = StringUtils.isEmpty(command.password())
            ? null
            : secretCipher.encrypt(command.password());
        ExportTaskPayloadDTO payload = ExportTaskPayloadDTO.builder()
            .template(snapshot)
            .recordIds(range.recordIds())
            .query(range.query())
            .formats(formats)
            .outputMode(outputMode)
            .watermark(command.watermark())
            .passwordCipher(passwordCipher)
            .locale(localeTag)
            .timeZone(user.timeZone())
            .maxExportDocuments(maxDocuments)
            .zipPartMaxFiles(setting.zipPartMaxFiles())
            .zipPartMaxMb(setting.zipPartMaxMb())
            .mergedPdfMaxPages(setting.mergedPdfMaxPages())
            .maxFiles(maxDocuments)
            .build();

        return sysTaskService.submit(TaskSubmitCommandDTO.builder()
            .type(type)
            .businessModule(exporter.businessModule())
            .businessType(exporter.businessType())
            .businessNo(Objects.requireNonNullElse(snapshot.name(), command.templateCode()))
            .total(Math.toIntExact(count))
            .payload(payload)
            .build());
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Override
    @BizTransactional
    public Long submitDatasetTask(Exporter<?> exporter, ExportDataCommandDTO command) {
        exporterRegistry.require(exporter);
        if (command == null || command.templateId() == null) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "file.template.not-found");
        }

        // 1. 确认数据模板属于当前业务、已启用且格式为 XLSX 或 CSV，再校验所选列
        SysFileTemplate template = sysFileTemplateService.requireDatasetTemplate(exporter, command.templateId());
        FileFormat format = template.getFileFormat();
        if (format != FileFormat.XLSX && format != FileFormat.CSV) {
            throw BizException.i18n("export.format.invalid");
        }
        DatasetTemplateConfig config = DatasetTemplateConfig.parse(template.getConfig());
        var selectedColumns = DatasetExportGenerator.validateAndOrderColumns(config.columns(), command.columns());
        sysFileTemplateService.assertVisibleExportColumns(exporter, selectedColumns);

        // 2. 按用户时区换算日期范围，合并列表筛选条件后统计行数，超过 100 万行则拒绝导出
        String localeTag = LocaleUtils.normalizeTag(command.locale());
        UserContext user = UserContextHolder.require();
        ZoneId zone = ZoneId.of(user.timeZone());
        HalfOpenTimeRange timeRange = DatasetExportGenerator.validateAndBuildTimeRange(
            exporter, config.timeField(), config.maxSpanDays(), command.timeRange(), zone);

        ExportDataTaskPayloadDTO previewPayload = ExportDataTaskPayloadDTO.builder()
            .templateId(template.getId())
            .templateCode(template.getCode())
            .templateName(template.getName())
            .businessModule(exporter.businessModule())
            .businessType(exporter.businessType())
            .fileFormat(format)
            .formats(List.of(format))
            .locale(localeTag)
            .timeZone(user.timeZone())
            .timeField(timeRange == null ? null : timeRange.field())
            .timeRange(timeRange == null ? null : timeRange.range())
            .filter(command.filter())
            .templateColumns(config.columns())
            .columns(List.copyOf(command.columns()))
            .build();
        Map<String, Object> query = ExportDataTaskHandler.buildQuery(previewPayload);
        long total = exporter.count(query);
        if (total > DatasetExportGenerator.MAX_DATASET_ROWS) {
            throw BizException.i18n("export.data.rows.exceeded");
        }

        // 3. 加锁检查并发任务数，读取 XLSX 原件后再核对模板版本，避免文件与列配置不一致
        ExcelSetting setting = sysSettingValueService.getExcelSetting(UserContextHolder.tenantId());
        TaskType type = TaskType.of(TaskTypeSource.SYSTEM_EXPORT_DATA);
        checkConcurrentQuota(user.userId(), type.key(), setting);
        byte[] xlsxTemplate = null;
        if (format == FileFormat.XLSX) {
            xlsxTemplate = sysFileTemplateService.readTemplateFile(template);
            sysFileTemplateService.assertVersionUnchanged(template);
        }
        ExportDataTaskPayloadDTO payload = previewPayload.toBuilder().xlsxTemplate(xlsxTemplate).build();

        return sysTaskService.submit(TaskSubmitCommandDTO.builder()
            .type(type)
            .businessModule(exporter.businessModule())
            .businessType(exporter.businessType())
            .businessNo(StringUtils.defaultIfBlank(template.getName(), template.getCode()))
            .total(Math.toIntExact(total))
            .payload(payload)
            .build());
    }

    /**
     * 按工作区、用户和任务类型加锁，避免同时提交的请求都通过并发上限检查
     *
     * @param userId  用户 ID
     * @param typeKey 任务类型键
     * @param setting 工作区导入导出设置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private void checkConcurrentQuota(Long userId, String typeKey, ExcelSetting setting) {
        int maxConcurrent = Math.max(1, setting.maxConcurrent());
        Long tenantId = UserContextHolder.tenantId();
        sysTaskRepository.lockSubmissions(tenantId, userId, typeKey);
        if (sysTaskRepository.countActive(tenantId, userId, typeKey) >= maxConcurrent) {
            throw BizException.i18n("task.concurrent.limit", String.valueOf(maxConcurrent));
        }
    }

    /**
     * 按模板编码和语言查询当前工作区生效的单据模板
     *
     * @param exporter 业务的导出器
     * @param code     模板编码
     * @param locale   目标语言编码
     * @return {@link List} 生效的一组记录
     * @throws BizException 找不到匹配编码和语言的模板时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    private List<SysFileTemplate> requireGroup(Exporter<?> exporter, String code, String locale) {
        if (StringUtils.isBlank(code)) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "file.template.not-found");
        }
        List<SysFileTemplate> group = sysFileTemplateService.getEffectiveGroup(exporter, code, locale);
        if (group.isEmpty()) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "file.template.not-found");
        }
        return group;
    }
}
