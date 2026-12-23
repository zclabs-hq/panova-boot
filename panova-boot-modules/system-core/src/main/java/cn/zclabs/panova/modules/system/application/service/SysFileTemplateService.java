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
import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.dto.IdVersionDTO;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.*;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import cn.zclabs.panova.modules.system.api.dict.SysDictApi;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.FileTemplateType;
import cn.zclabs.panova.modules.system.api.enums.ImportScope;
import cn.zclabs.panova.modules.system.api.exports.dto.*;
import cn.zclabs.panova.modules.system.api.exports.spi.Exporter;
import cn.zclabs.panova.modules.system.api.file.dto.FileContentDTO;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportPurpose;
import cn.zclabs.panova.modules.system.api.imports.spi.Importer;
import cn.zclabs.panova.modules.system.application.assembler.SysFileTemplateAssembler;
import cn.zclabs.panova.modules.system.application.dto.file.*;
import cn.zclabs.panova.modules.system.application.dto.template.TemplateSnapshotDTO;
import cn.zclabs.panova.modules.system.controller.vo.file.*;
import cn.zclabs.panova.modules.system.domain.constants.SystemFileTypes;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.entity.SysFileTemplate;
import cn.zclabs.panova.modules.system.domain.repository.SysFileTemplateRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.setting.MessageSetting;
import cn.zclabs.panova.modules.system.domain.valueobject.DatasetTemplateConfig;
import cn.zclabs.panova.modules.system.domain.valueobject.ExportTemplateConfig;
import cn.zclabs.panova.modules.system.domain.valueobject.ImportTemplateConfig;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExportModelBuilder;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExporterRegistry;
import cn.zclabs.panova.modules.system.infrastructure.imports.ImporterRegistry;
import cn.zclabs.panova.modules.system.infrastructure.template.DatasetTemplateInspector;
import cn.zclabs.panova.modules.system.infrastructure.template.GotenbergClient;
import cn.zclabs.panova.modules.system.infrastructure.template.TemplateRenderer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 管理导入模板（IMPORT）、单据模板（DOCUMENT）和数据模板（DATASET）
 * <p>
 * 租户按编码整组覆盖平台模板，单据模板和数据模板按语言和格式分别保存
 * 模板文件在 sys_file 中登记，归属为 system:template:模板 ID
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-13
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysFileTemplateService {

    /**
     * 填充列表模板时存放有序记录集合的字段名
     */
    public static final String RECORDS_FIELD = "records";

    /**
     * 文件业务来源字典编码
     */
    private static final String FILE_BUSINESS_SOURCE_DICT = "file_business_source";

    /**
     * 模板预留的顶层字段名，不能用作业务导出器的 recordKey
     */
    private static final Set<String> FORBIDDEN_RECORD_KEYS = Set.of("brand", "custom", "records", "label", "meta");

    /**
     * 单份模板原件的读取上限
     */
    private static final int MAX_SOURCE_BYTES = 10 * 1024 * 1024;

    /**
     * HTML 打印允许的纸张
     */
    private static final Set<String> PAPERS = Set.of("A4", "A5", "Letter");

    /**
     * HTML 打印边距上限，毫米
     */
    private static final int MAX_MARGIN_MM = 70;

    /**
     * 预览数据模板或列表模板时示例数据重复的次数
     */
    private static final int LIST_EXAMPLE_SIZE = 2;

    private final ExporterRegistry exporterRegistry;
    private final ImporterRegistry importerRegistry;

    private final OperationLogRecorder operationLog;

    private final SysFileTemplateRepository sysFileTemplateRepository;
    private final SysTenantRepository sysTenantRepository;

    private final SysFileTemplateAssembler sysFileTemplateAssembler;

    private final SysFileService sysFileService;
    private final SysSettingValueService sysSettingValueService;

    private final SysDictApi sysDictApi;

    private final ExportModelBuilder exportModelBuilder;
    private final GotenbergClient gotenbergClient;
    private final TemplateRenderer templateRenderer;

    /**
     * 模板维护页的记录：本工作区的记录，租户工作区另加可继承的平台记录，含已停用
     *
     * @param query 业务、模板类型、语言和关键词筛选
     * @return {@link List} 模板记录，本工作区在前，其次平台
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public List<SysFileTemplateVO> listTemplates(SysFileTemplateQueryDTO query) {
        Long tenantId = UserContextHolder.tenantId();
        String locale = StringUtils.trimToNull(query.locale());
        List<SysFileTemplate> records = new ArrayList<>(sysFileTemplateRepository.findByWorkspace(tenantId,
            query.businessModule(), query.businessType(), query.templateType(), locale));
        if (tenantId != null) {
            records.addAll(sysFileTemplateRepository.findByWorkspace(null,
                query.businessModule(), query.businessType(), query.templateType(), locale));
        }
        List<SysFileTemplateVO> views = toVOs(records);
        String keyword = StringUtils.trimToNull(query.keyword());
        if (keyword == null) {
            return views;
        }
        return views.stream().filter(vo -> matchesKeyword(vo, keyword)).toList();
    }

    /**
     * 已注册导出器的业务列表，包含本地化名称和可选时间字段
     *
     * @return {@link List} 可导出业务列表，按编码排序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public List<SysExportBusinessVO> listExportBusinesses() {
        Locale locale = LocaleContextHolder.getLocale();
        return exporterRegistry.businessCodes().stream()
            .map(code -> {
                String[] parts = StringUtils.split(code, Chars.COLON, 2);
                Exporter<?> exporter = exporterRegistry.require(parts[0], parts[1]);
                return SysExportBusinessVO.builder()
                    .businessModule(exporter.businessModule())
                    .businessType(exporter.businessType())
                    .label(businessLabel(exporter.businessModule(), exporter.businessType(), locale))
                    .supportsDocument(true)
                    .supportsDataset(true)
                    .timeFields(translateTimeFields(exporter, locale))
                    .build();
            })
            .toList();
    }

    /**
     * 按字段权限过滤隐藏列，返回业务的导出字段、自定义字段、可选时间字段和示例数据
     *
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @param templateType   模板类型，单据模板或数据模板
     * @return {@link SysExportFieldsVO} 导出字段
     * @throws BizException 模板类型不支持或导出器声明不合法时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public SysExportFieldsVO getExportFields(String businessModule, String businessType,
                                             FileTemplateType templateType) {
        // 1. 检查模板类型，查找业务导出器并核对记录键是否与保留名称冲突
        if (templateType != null && templateType != FileTemplateType.DOCUMENT
            && templateType != FileTemplateType.DATASET) {
            throw BizException.i18n("file-template.type.invalid");
        }
        Exporter<?> exporter = exporterRegistry.require(businessModule, businessType);
        assertValidRecordKey(exporter);

        // 2. 变量、标签和示例都按当前用户可见的列生成
        Locale locale = LocaleContextHolder.getLocale();
        Map<String, String> variables = new TreeMap<>();
        exportModelBuilder.variables(exporter).forEach((path, type) -> variables.put(path, type.getName()));
        return SysExportFieldsVO.builder()
            .variables(variables)
            .labels(exportModelBuilder.labels(exporter, locale))
            .customFields(exporter.customFields().keySet().stream().sorted().toList())
            .timeFields(translateTimeFields(exporter, locale))
            .example(exportModelBuilder.buildExample(exporter, UserContextHolder.zoneId()))
            .build();
    }

    /**
     * 某个业务声明的导入用途清单，供导入模板维护页选择
     *
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @return {@link List} 导入用途清单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public List<SysImportPurposeVO> listImportPurposes(String businessModule, String businessType) {
        return importerRegistry.listPurposes(businessModule, businessType).stream()
            .map(sysFileTemplateAssembler::toImportPurposeVO)
            .toList();
    }

    /**
     * 识别模板的表头和数据行占位符，并找出 XLSX 中的公式列及其引用的列
     *
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @param fileName       上传文件名
     * @param content        文件字节内容
     * @return {@link SysDatasetInspectVO} 识别结果
     * @throws BizException 业务未登记导出器或文件无法识别时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public SysDatasetInspectVO inspectDataset(String businessModule, String businessType, String fileName, byte[] content) {
        Exporter<?> exporter = exporterRegistry.require(businessModule, businessType);
        assertValidRecordKey(exporter);
        Set<String> knownPaths = exportModelBuilder.variables(exporter).keySet();
        return DatasetTemplateInspector.inspect(fileName, content, knownPaths);
    }

    /**
     * 上传模板文件，文件暂不关联业务，保存模板时再绑定
     *
     * @param name  原始文件名
     * @param input 文件流，由调用方关闭
     * @return {@link SysFileVO} 已登记的文件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public SysFileVO uploadFile(String name, InputStream input) {
        return DataScopeContextHolder.callUnscoped(
            () -> sysFileService.create(SysFileUploadDTO.builder().name(name).build(), input));
    }

    /**
     * 新建一条模板记录并绑定模板文件
     *
     * @param dto 新建请求
     * @return {@link Long} 模板 ID
     * @throws BizException 业务不可用、编码重复、配置不合法或占位符有误时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @BizTransactional
    public Long create(SysFileTemplateCreateDTO dto) {
        Long tenantId = UserContextHolder.tenantId();
        String locale = normalizeCreateLocale(dto.templateType(), dto.locale());
        assertBusiness(dto.templateType(), dto.businessModule(), dto.businessType());
        if (sysFileTemplateRepository.exists(tenantId, dto.businessModule(), dto.businessType(), dto.templateType(),
            dto.code(), locale, dto.fileFormat())) {
            throw BizException.i18n("file.template.code.duplicate", dto.code());
        }

        String config = buildConfigJson(dto.templateType(), dto.fileFormat(), dto);
        SysFileTemplate template = sysFileTemplateAssembler.toNewEntity(dto, locale, tenantId, config);
        validate(template, workspaceGroup(template));

        try {
            sysFileTemplateRepository.save(template);
        } catch (DuplicateKeyException ex) {
            throw BizException.i18n("file.template.code.duplicate", dto.code());
        }

        if (template.hasFile()) {
            DataScopeContextHolder.runUnscoped(() -> sysFileService.replaceBusinessFile(SystemFileTypes.TEMPLATE,
                template.getId(), template.getFileId()));
        }
        operationLog.create(template.getId(), template.getCode())
            .record("system.operation.file-template.create");
        return template.getId();
    }

    /**
     * 修改一条模板记录；文件 ID 变化时绑定新文件并逻辑删除旧文件
     *
     * @param id  模板 ID
     * @param dto 修改请求
     * @throws BizException 模板不存在、试图更改语言、配置不合法或版本冲突时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @BizTransactional
    public void update(Long id, SysFileTemplateUpdateDTO dto) {
        SysFileTemplate template = requireOwn(id);
        if (StringUtils.isNotBlank(dto.locale()) && !Objects.equals(dto.locale(), template.getLocale())) {
            throw BizException.i18n("file-template.locale.immutable");
        }
        boolean fileReplaced = dto.fileId() != null && !Objects.equals(template.getFileId(), dto.fileId());

        VersionChecks.assertMatches(template.getVersion(), dto.version());
        applyUpdate(template, dto);
        validate(template, workspaceGroup(template));

        VersionChecks.assertUpdated(sysFileTemplateRepository.update(template));

        if (fileReplaced) {
            DataScopeContextHolder.runUnscoped(
                () -> sysFileService.replaceBusinessFile(SystemFileTypes.TEMPLATE, id, dto.fileId()));
        }
        operationLog.update(id, template.getCode())
            .record("system.operation.file-template.update");
    }

    /**
     * 按预期版本删除当前工作区的模板记录和文件，若同编码、同语言的 PDF 仍引用该格式，则禁止删除
     *
     * @param id      模板 ID
     * @param version 乐观锁版本号
     * @throws BizException 模板不存在、仍是同编码同语言 PDF 的源格式或版本冲突时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @BizTransactional
    public void remove(Long id, Integer version) {
        SysFileTemplate template = requireOwn(id);
        int expectedVersion = VersionChecks.assertMatches(template.getVersion(), version);
        if (template.isDocument() && workspaceGroup(template).stream()
            .anyMatch(other -> other.getFileFormat() == FileFormat.PDF
                && ExportTemplateConfig.parse(other.getConfig()).source() == template.getFileFormat())) {
            throw BizException.i18n("file.template.source.in-use");
        }
        VersionChecks.assertUpdated(sysFileTemplateRepository.removeByIdAndVersion(
            template.getTenantId(), id, expectedVersion));
        DataScopeContextHolder.runUnscoped(
            () -> sysFileService.onBusinessRemoved(SystemFileTypes.TEMPLATE, List.of(id)));
        operationLog.delete(id, template.getCode())
            .record("system.operation.file-template.remove");
    }

    /**
     * 将同一编码下所有语言和格式的平台模板复制到当前租户，整组覆盖平台模板
     *
     * @param dto 业务、模板类型、编码及来源平台模板组各模板的 ID 与版本号
     * @throws BizException 本工作区已有这个编码、没有可继承的记录或成员版本集合不匹配时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void override(SysFileTemplateGroupOverrideDTO dto) {
        Map<Long, Integer> expectedMembers = indexUniqueMembers(dto.sourceMembers());
        Long tenantId = UserContextHolder.tenantId();
        if (sysFileTemplateRepository.existsGroup(tenantId, dto.businessModule(), dto.businessType(),
            dto.templateType(), dto.code())) {
            throw BizException.i18n("file.template.code.duplicate", dto.code());
        }
        List<SysFileTemplate> inherited = inheritedGroup(
            dto.businessModule(), dto.businessType(), dto.templateType(), dto.code());
        if (inherited.isEmpty()) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "file.template.not-found");
        }
        assertMembersMatch(inherited, expectedMembers);

        for (SysFileTemplate source : inherited) {
            SysFileTemplate copy = sysFileTemplateAssembler.toWorkspaceCopy(source, tenantId, source.getConfig());
            boolean hasFile = source.hasFile();
            if (hasFile) {
                copy.setFileId(copyFile(source));
            }
            try {
                sysFileTemplateRepository.save(copy);
            } catch (DuplicateKeyException ex) {
                throw BizException.of(ResultCode.CONCURRENT_UPDATE);
            }
            if (hasFile) {
                DataScopeContextHolder.runUnscoped(() -> sysFileService.replaceBusinessFile(SystemFileTypes.TEMPLATE,
                    copy.getId(), copy.getFileId()));
            }
        }
        operationLog.create(null, dto.code()).record("system.operation.file-template.override");
    }

    /**
     * 按各模板的 ID 与版本号集合删除租户在该编码下的全部记录，恢复继承平台模板
     *
     * @param dto 业务、模板类型、编码及模板组标识及本租户当前模板列表（含各条 ID 与版本号）
     * @throws BizException 没有可继承的记录、本租户成员集合或版本不匹配时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    @Transactional(isolation = Isolation.SERIALIZABLE, rollbackFor = Exception.class)
    public void restore(SysFileTemplateGroupRestoreDTO dto) {
        Map<Long, Integer> expectedMembers = indexUniqueMembers(dto.members());
        Long tenantId = UserContextHolder.tenantId();
        List<SysFileTemplate> own = sysFileTemplateRepository.findGroup(tenantId,
            dto.businessModule(), dto.businessType(), dto.templateType(), dto.code(), null);
        if (own.isEmpty()) {
            throw BizException.of(ResultCode.CONCURRENT_UPDATE);
        }
        if (inheritedGroup(dto.businessModule(), dto.businessType(), dto.templateType(), dto.code()).isEmpty()) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "file.template.not-found");
        }
        assertMembersMatch(own, expectedMembers);
        List<SysFileTemplate> ordered = own.stream()
            .sorted(Comparator.comparing(SysFileTemplate::getId))
            .toList();
        for (SysFileTemplate member : ordered) {
            VersionChecks.assertUpdated(sysFileTemplateRepository.removeByIdAndVersion(
                tenantId, member.getId(), member.getVersion()));
        }
        List<Long> ids = ordered.stream().map(SysFileTemplate::getId).toList();
        DataScopeContextHolder.runUnscoped(() -> sysFileService.onBusinessRemoved(SystemFileTypes.TEMPLATE, ids));
        operationLog.delete(null, dto.code()).record("system.operation.file-template.restore");
    }

    /**
     * 打开本工作区模板的文件，供模板页下载
     *
     * @param id 模板 ID
     * @return {@link FileContentDTO} 文件流，由调用方关闭
     * @throws BizException 模板不存在或没有文件时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public FileContentDTO getContent(Long id) {
        SysFileTemplate template = requireOwn(id);
        if (!template.hasFile()) {
            throw BizException.i18n("file.template.file-missing");
        }
        return openFile(template);
    }

    /**
     * 用示例数据预览编辑中的单据模板或数据模板，预览不改变生效版本
     *
     * @param dto 编辑中的内容，编辑中预览时传 id，支持传入语言和 PDF 水印参数
     * @return {@link FileContentDTO} 填充示例数据后的文件
     * @throws BizException 内容不完整、占位符有误或转换失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public FileContentDTO preview(SysFileTemplateCreateDTO dto) {
        // 1. 检查水印角度，根据新建或编辑请求生成模板草稿
        assertValidWatermark(dto.watermark());
        Long id = dto.id();
        SysFileTemplate draft;
        if (id == null) {
            String locale = normalizeCreateLocale(dto.templateType(), dto.locale());
            draft = sysFileTemplateAssembler.toNewEntity(dto, locale, UserContextHolder.tenantId(), null);
        } else {
            draft = requireOwn(id);
            if (StringUtils.isNotBlank(dto.locale()) && !Objects.equals(dto.locale(), draft.getLocale())) {
                throw BizException.i18n("file-template.locale.immutable");
            }
            draft.setName(dto.name());
            if (dto.fileId() != null) {
                draft.setFileId(dto.fileId());
            }
        }

        // 2. 检查导出器和模板配置，按模板类型生成预览文件
        if (draft.isImport()) {
            throw BizException.i18n("export.format.invalid");
        }
        Exporter<?> exporter = exporterRegistry.require(draft.getBusinessModule(), draft.getBusinessType());
        assertValidRecordKey(exporter);
        draft.setConfig(buildConfigJson(draft.getTemplateType(), draft.getFileFormat(), dto));

        FileFormat format = draft.getFileFormat();
        if (draft.isDataset()) {
            validateDataset(draft, exporter);
            byte[] bytes = renderDatasetExample(draft, exporter);
            return FileContentDTO.ofBytes("template-preview" + Chars.DOT + format.extension(),
                format.getMimeType(), bytes);
        }

        List<SysFileTemplate> group = withDraft(workspaceGroup(draft), draft);
        validateDocument(draft, group);
        byte[] bytes = renderExample(exporter, group, format, draft.getLocale(), dto.watermark());
        return FileContentDTO.ofBytes("template-preview" + Chars.DOT + format.extension(), format.getMimeType(), bytes);
    }

    /**
     * 只列出当前工作区已启用的模板，用户须有相应的导入、单据导出或数据导出权限
     *
     * @param query 业务、模板类型与可选导入范围
     * @return {@link List} 可选模板列表，单据和数据模板按编码分组，每组包含各语言版本
     * @throws BizException 业务未登记对应实现或缺少权限时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public List<SysAvailableTemplateVO> listAvailable(SysFileTemplateAvailableQueryDTO query) {
        if (query.templateType() == FileTemplateType.IMPORT) {
            List<SysFileTemplate> templates = availableImports(query);
            Map<Long, SysFile> files = availableFiles(templates);
            return templates.stream()
                .map(template -> availableImport(template, template.hasFile() ? files.get(template.getFileId()) : null))
                .toList();
        }
        return listAvailableExports(query);
    }

    /**
     * 下载导入样例文件，模板必须属于指定业务，并在当前工作区生效且已启用
     *
     * @param id    导入模板 ID
     * @param query 业务模块和业务类型，模板类型固定为导入
     * @return {@link FileContentDTO} 文件流，由调用方关闭
     * @throws BizException 模板不可用或没有导入权限时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public FileContentDTO getAvailableContent(Long id, SysFileTemplateAvailableQueryDTO query) {
        SysFileTemplate template = availableImports(query).stream()
            .filter(candidate -> Objects.equals(candidate.getId(), id))
            .findFirst()
            .orElseThrow(() -> BizException.i18n(ResultCode.NOT_FOUND, "file.template.not-found"));
        if (!template.hasFile()) {
            throw BizException.i18n("file.template.file-missing");
        }
        return openFile(template);
    }

    /**
     * 按模板 ID 读取当前工作区生效且启用的导入模板
     *
     * @param tenantId   工作区租户，平台为 null
     * @param templateId 导入模板 ID
     * @return {@link SysFileTemplate} 导入模板
     * @throws BizException 模板不存在、已停用、已被租户覆盖或未绑定导入用途时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public SysFileTemplate requireImportTemplateById(Long tenantId, Long templateId) {
        SysFileTemplate template = findEffectiveById(tenantId, templateId);
        if (template == null || !template.isImport() || !CommonStatus.ENABLED.matches(template.getStatus())) {
            throw BizException.i18n("import.template.invalid");
        }
        ImportTemplateConfig config = ImportTemplateConfig.parse(template.getConfig());
        if (StringUtils.isBlank(config.purpose())) {
            throw BizException.i18n("import.template.invalid");
        }
        return template;
    }

    /**
     * 提交和执行后台任务时，按模板 ID 和导入用途读取生效的模板
     *
     * @param tenantId   任务所属租户
     * @param templateId 导入模板 ID
     * @param purpose    导入用途编码，为空时只按 ID 检查模板是否生效
     * @return {@link SysFileTemplate} 导入模板
     * @throws BizException 模板不可用或用途不匹配时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public SysFileTemplate requireImportTemplate(Long tenantId, Long templateId, String purpose) {
        SysFileTemplate template = requireImportTemplateById(tenantId, templateId);
        ImportTemplateConfig config = ImportTemplateConfig.parse(template.getConfig());
        if (purpose != null && !Objects.equals(purpose, config.purpose())) {
            throw BizException.i18n("import.template.invalid");
        }
        return template;
    }

    /**
     * 按模板 ID 与导出器读取当前工作区生效且启用的数据模板
     *
     * @param exporter   业务导出器
     * @param templateId 数据模板 ID
     * @return {@link SysFileTemplate} 数据模板
     * @throws BizException 模板不存在、已停用、不属于该业务或已被租户覆盖时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public SysFileTemplate requireDatasetTemplate(Exporter<?> exporter, Long templateId) {
        SysFileTemplate template = findEffectiveById(UserContextHolder.tenantId(), templateId);
        boolean usable = template != null && template.isDataset()
            && CommonStatus.ENABLED.matches(template.getStatus())
            && Objects.equals(exporter.businessModule(), template.getBusinessModule())
            && Objects.equals(exporter.businessType(), template.getBusinessType());
        if (!usable) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "file.template.not-found");
        }
        return template;
    }

    /**
     * 检查模板版本，记录不存在或版本与读取时不一致时抛出并发冲突异常
     *
     * @param template 模板记录
     * @throws BizException 版本不匹配或参数缺失时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public void assertVersionUnchanged(SysFileTemplate template) {
        if (template == null || ObjectUtils.anyNull(template.getId(), template.getVersion())
            || !sysFileTemplateRepository.existsVersion(template.getTenantId(), template.getId(), template.getVersion())) {
            throw BizException.of(ResultCode.CONCURRENT_UPDATE);
        }
    }

    /**
     * 读取模板文件的原始字节
     *
     * @param template 模板记录
     * @return {@code byte[]} 文件内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public byte[] readTemplateFile(SysFileTemplate template) {
        return read(template, false);
    }

    /**
     * XLSX 预览和导出共用当前工作区的品牌信息、业务名称和字段标签
     *
     * @param exporter 业务导出器
     * @param locale   文档语言
     * @return {@link Map} 模板中除明细行以外的数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public Map<String, Object> datasetModel(Exporter<?> exporter, Locale locale) {
        TemplateSnapshotDTO snapshot = TemplateSnapshotDTO.builder()
            .brand(brand(null))
            .custom(Map.of())
            .labels(exportModelBuilder.labels(exporter, locale))
            .businessName(businessLabel(exporter.businessModule(), exporter.businessType(), locale))
            .build();
        return model(snapshot, Map.of());
    }

    /**
     * 按编码和语言查询单据模板，租户已覆盖该编码时，即使缺少目标语言也不再查平台
     *
     * @param exporter 业务的导出器
     * @param code     模板编码
     * @param locale   目标语言编码，例如 zh-CN 或 en-US
     * @return {@link List} 该语言下的生效记录，找不到时为空
     * @throws BizException 语言参数不合法时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public List<SysFileTemplate> getEffectiveGroup(Exporter<?> exporter, String code, String locale) {
        String normalized = normalizeQueryLocale(locale);
        Long tenantId = UserContextHolder.tenantId();
        if (tenantId != null) {
            List<SysFileTemplate> ownCode = sysFileTemplateRepository.findGroup(tenantId, exporter.businessModule(),
                exporter.businessType(), FileTemplateType.DOCUMENT, code, null);
            if (!ownCode.isEmpty()) {
                return ownCode.stream().filter(record -> normalized.equals(record.getLocale())).toList();
            }
        }
        return sysFileTemplateRepository.findGroup(null, exporter.businessModule(),
            exporter.businessType(), FileTemplateType.DOCUMENT, code, normalized);
    }

    /**
     * 按编码、语言和格式保存本次导出的模板快照，读取原件后复核记录版本
     *
     * @param exporter     业务的导出器
     * @param group        生效的一组记录
     * @param formats      要生成的格式，须均已维护并启用
     * @param locale       目标文档语言
     * @param brand        本次品牌覆盖，可为空
     * @param customFields 本次自定义字段，可为空
     * @return {@link TemplateSnapshotDTO} 生成所需的完整输入
     * @throws BizException 缺少指定语言或格式、模板已停用或版本冲突时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public TemplateSnapshotDTO snapshot(Exporter<?> exporter, List<SysFileTemplate> group,
                                        Collection<FileFormat> formats, String locale,
                                        TemplateBrandDTO brand, Map<String, Object> customFields) {
        String normalized = normalizeQueryLocale(locale);
        List<SysFileTemplate> localeGroup = group.stream()
            .filter(record -> normalized.equals(record.getLocale()))
            .toList();
        if (localeGroup.isEmpty()) {
            throw BizException.i18n("export.format.invalid");
        }
        TemplateSnapshotDTO snapshot = buildSnapshot(exporter, localeGroup, formats, normalized, brand, customFields,
            false);

        localeGroup.stream()
            .filter(record -> snapshot.versions().containsKey(record.getFileFormat())
                || record.getFileFormat() == snapshot.pdfSource())
            .forEach(this::assertVersionUnchanged);
        return snapshot;
    }

    /**
     * 合并业务记录、品牌信息、自定义字段和多语言标签等模板数据
     *
     * @param snapshot 本次导出固定的模板快照
     * @param record   业务记录的字段
     * @return {@link Map} 模板数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    public static Map<String, Object> model(TemplateSnapshotDTO snapshot, Map<String, Object> record) {
        return model(snapshot, record, null);
    }

    /**
     * 合并业务记录、品牌信息、自定义字段、多语言标签和单据编号等模板数据
     *
     * @param snapshot 本次导出固定的模板快照
     * @param record   业务记录的字段
     * @param recordNo 单据编号，供共享页脚显示，可为空
     * @return {@link Map} 模板数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static Map<String, Object> model(TemplateSnapshotDTO snapshot, Map<String, Object> record,
                                            String recordNo) {
        Map<String, Object> model = new LinkedHashMap<>(record);
        model.put("brand", snapshot.brand());
        model.put("custom", snapshot.custom());
        if (ObjectUtils.isNotEmpty(snapshot.labels())) {
            // 任务排队期间可能收回权限，只保留本批实际包含的列，允许可见字段的值为空
            Map<String, String> labels = new LinkedHashMap<>(snapshot.labels());
            if (!record.isEmpty()) {
                labels.keySet().removeIf(path -> {
                    Object parent = MapPathUtils.readPath(record, StringUtils.substringBeforeLast(path, Chars.DOT));
                    return !(parent instanceof Map<?, ?> map) || !map.containsKey(StringUtils.substringAfterLast(path, Chars.DOT));
                });
            }
            model.put("label", MapPathUtils.expandDotPaths(labels));
        }
        Map<String, Object> meta = new LinkedHashMap<>();
        if (StringUtils.isNotBlank(snapshot.businessName())) {
            meta.put("businessName", snapshot.businessName());
        } else if (StringUtils.isBlank(recordNo) && StringUtils.isNotBlank(snapshot.name())) {
            meta.put("businessName", snapshot.name());
        }
        if (StringUtils.isNotBlank(recordNo)) {
            meta.put("recordNo", recordNo);
        }
        if (!meta.isEmpty()) {
            model.put("meta", meta);
        }
        return model;
    }

    /**
     * 筛选当前工作区可用且符合导入范围的导入模板
     *
     * @param query 业务和导入范围
     * @return {@link List} 可选的导入模板
     * @throws BizException 业务未登记导入器或当前用户无导入权限时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private List<SysFileTemplate> availableImports(SysFileTemplateAvailableQueryDTO query) {
        Importer importer = importerRegistry.find(query.businessModule(), query.businessType()).orElse(null);
        if (importer == null || !StpUtil.hasPermission(importer.importPermission())) {
            throw BizException.of(ResultCode.FORBIDDEN);
        }

        ImportScope expectedScope = query.purpose();
        Map<String, ImportPurpose> purposes = importerRegistry
            .listPurposes(query.businessModule(), query.businessType()).stream()
            .collect(Collectors.toMap(ImportPurpose::code, Function.identity(), (first, _) -> first));

        return effectiveImports(query.businessModule(), query.businessType()).stream()
            .filter(template -> {
                ImportTemplateConfig config = ImportTemplateConfig.parse(template.getConfig());
                ImportPurpose purpose = purposes.get(config.purpose());
                return purpose != null && (expectedScope == null || purpose.scope() == expectedScope);
            })
            .toList();
    }

    /**
     * 列出当前工作区可用的导入模板；租户模板无论是否启用，都优先于同编码的平台模板
     *
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @return {@link List} 启用的导入模板，按排序和编码排列
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private List<SysFileTemplate> effectiveImports(String businessModule, String businessType) {
        Long tenantId = UserContextHolder.tenantId();
        List<SysFileTemplate> own = tenantId == null ? List.of()
            : sysFileTemplateRepository.findByWorkspace(tenantId, businessModule, businessType, FileTemplateType.IMPORT,
            null);
        Set<String> ownCodes = own.stream().map(SysFileTemplate::getCode).collect(Collectors.toSet());
        Stream<SysFileTemplate> platform = sysFileTemplateRepository.findByWorkspace(null, businessModule,
                businessType, FileTemplateType.IMPORT, null).stream()
            .filter(template -> !ownCodes.contains(template.getCode()));
        return Stream.concat(own.stream(), platform)
            .filter(template -> CommonStatus.ENABLED.matches(template.getStatus()))
            .sorted(Comparator.comparing(SysFileTemplate::getSort).thenComparing(SysFileTemplate::getCode))
            .toList();
    }

    /**
     * 先按编码选定租户或平台的整组模板，再筛选启用的记录并按语言和格式列出选项
     *
     * @param query 业务和模板类型
     * @return {@link List} 可选模板列表
     * @throws BizException 业务没有登记导出器或没有对应权限时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private List<SysAvailableTemplateVO> listAvailableExports(SysFileTemplateAvailableQueryDTO query) {
        Exporter<?> exporter = exporterRegistry.require(query.businessModule(), query.businessType());
        assertValidRecordKey(exporter);
        String permission = query.templateType() == FileTemplateType.DATASET
            ? exporter.datasetPermission() : exporter.exportPermission();
        if (!StpUtil.hasPermission(permission)) {
            throw BizException.of(ResultCode.FORBIDDEN);
        }

        Long tenantId = UserContextHolder.tenantId();
        var groups = sysFileTemplateRepository.findWithPlatform(tenantId, exporter.businessModule(),
                exporter.businessType(), query.templateType()).stream()
            .collect(Collectors.groupingBy(SysFileTemplate::getCode));

        Locale requestLocale = LocaleContextHolder.getLocale();
        Predicate<String> visible = query.templateType() == FileTemplateType.DATASET
            ? visibleColumn(exporter) : _ -> true;
        return groups.values().stream()
            .map(group -> selectWorkspaceGroup(group, tenantId))
            .map(group -> group.stream()
                .filter(record -> CommonStatus.ENABLED.matches(record.getStatus()))
                .sorted(Comparator.comparing(SysFileTemplate::getLocale).thenComparing(SysFileTemplate::getFileFormat))
                .toList())
            .filter(group -> !group.isEmpty())
            .sorted(Comparator.comparing((List<SysFileTemplate> group) -> group.getFirst().getSort())
                .thenComparing(group -> group.getFirst().getCode()))
            .map(group -> availableExportGroup(query.templateType(), exporter, group, requestLocale, visible))
            .toList();
    }

    /**
     * 同一编码优先取本租户的整组记录，租户未配置时才用平台模板
     *
     * @param group    平台及本租户下同编码记录
     * @param tenantId 当前工作区租户，平台为 null
     * @return {@link List} 当前生效的一组记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static List<SysFileTemplate> selectWorkspaceGroup(List<SysFileTemplate> group, Long tenantId) {
        if (tenantId == null) {
            return group;
        }
        List<SysFileTemplate> own = group.stream()
            .filter(record -> tenantId.equals(record.getTenantId()))
            .toList();
        return own.isEmpty() ? group : own;
    }

    /**
     * 将同一编码的单据模板或数据模板按语言分组，生成一个模板选项
     *
     * @param templateType  模板类型
     * @param exporter      业务导出器
     * @param group         已启用且生效的一组记录
     * @param requestLocale 当前请求语言
     * @param visible       判断当前用户能否使用该列
     * @return {@link SysAvailableTemplateVO} 可用模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private SysAvailableTemplateVO availableExportGroup(FileTemplateType templateType, Exporter<?> exporter,
                                                        List<SysFileTemplate> group, Locale requestLocale,
                                                        Predicate<String> visible) {
        // 1. 按模板语言分组，先显示 zh-CN，再显示 en-US
        Map<String, List<SysFileTemplate>> byLocale = group.stream()
            .collect(Collectors.groupingBy(
                record -> StringUtils.defaultIfBlank(record.getLocale(), LocaleUtils.DEFAULT_TAG),
                LinkedHashMap::new, Collectors.toList()));
        List<String> orderedLocales = byLocale.keySet().stream()
            .sorted(Comparator.comparingInt(LocaleUtils::orderOf).thenComparing(Function.identity()))
            .toList();

        // 2. 分别整理各语言版本的名称、可用格式和数据模板的时间字段
        List<ExportTimeFieldDTO> timeFields = templateType == FileTemplateType.DATASET
            ? translateTimeFields(exporter, requestLocale) : List.of();
        Map<String, String> timeFieldLabels = timeFields.stream()
            .collect(Collectors.toMap(ExportTimeFieldDTO::key, ExportTimeFieldDTO::label, (first, _) -> first));

        List<SysAvailableVariantVO> variants = orderedLocales.stream().map(localeCode -> {
            List<SysFileTemplate> localeRecords = byLocale.get(localeCode).stream()
                .sorted(Comparator.comparing(SysFileTemplate::getFileFormat))
                .toList();
            Locale variantLocale = LocaleUtils.parse(localeCode);
            SysFileTemplate sample = localeRecords.getFirst();
            List<SysAvailableFormatVO> formats = localeRecords.stream()
                .map(record -> toAvailableFormat(record, templateType, timeFieldLabels, visible))
                .toList();
            return SysAvailableVariantVO.builder()
                .locale(localeCode)
                .name(sysFileTemplateAssembler.translate(sample.getName(), variantLocale))
                .description(sysFileTemplateAssembler.translate(sample.getDescription(), variantLocale))
                .formats(formats)
                .build();
        }).toList();

        // 3. 按请求语言选择默认显示的版本，返回该组模板的可用选项
        String preferredLocale = requestLocale.toLanguageTag();
        SysAvailableVariantVO preferredVariant = variants.stream()
            .filter(variant -> variant.locale().equalsIgnoreCase(preferredLocale)
                || LocaleUtils.parse(variant.locale()).getLanguage()
                .equalsIgnoreCase(requestLocale.getLanguage()))
            .findFirst()
            .orElse(variants.getFirst());

        SysFileTemplate first = group.getFirst();
        List<String> customFields = templateType == FileTemplateType.DATASET
            ? List.of() : exporter.customFields().keySet().stream().sorted().toList();
        return SysAvailableTemplateVO.builder()
            .templateType(templateType)
            .code(first.getCode())
            .name(preferredVariant.name())
            .description(preferredVariant.description())
            .archiveFile(group.stream().anyMatch(record -> FlagUtils.isTrue(record.getArchiveFile())))
            .sort(first.getSort())
            .customFields(customFields)
            .timeFields(timeFields)
            .variants(variants)
            .build();
    }

    /**
     * 将单据模板或数据模板的一条记录转为格式选项
     *
     * @param record          模板记录
     * @param templateType    模板类型
     * @param timeFieldLabels 已按请求语言翻译的时间字段显示名称映射
     * @param visible         判断当前用户能否使用该列
     * @return {@link SysAvailableFormatVO} 格式选项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static SysAvailableFormatVO toAvailableFormat(SysFileTemplate record, FileTemplateType templateType,
                                                          Map<String, String> timeFieldLabels,
                                                          Predicate<String> visible) {
        if (templateType == FileTemplateType.DATASET) {
            DatasetTemplateConfig dataset = DatasetTemplateConfig.parse(record.getConfig());
            String timeField = StringUtils.trimToNull(dataset.timeField());
            List<ExportDatasetColumnDTO> visibleColumns = dataset.columns().stream()
                .filter(column -> Objects.nonNull(column) && visible.test(column.key()))
                .toList();
            return SysAvailableFormatVO.builder()
                .templateId(record.getId())
                .fileFormat(record.getFileFormat())
                .archiveFile(FlagUtils.isTrue(record.getArchiveFile()))
                .columns(visibleColumns)
                .timeField(timeField)
                .timeFieldLabel(timeField == null ? null : timeFieldLabels.get(timeField))
                .maxSpanDays(dataset.maxSpanDays())
                .build();
        }
        ExportTemplateConfig config = ExportTemplateConfig.parse(record.getConfig());
        return SysAvailableFormatVO.builder()
            .templateId(record.getId())
            .fileFormat(record.getFileFormat())
            .archiveFile(FlagUtils.isTrue(record.getArchiveFile()))
            .source(config.source())
            .columns(List.of())
            .build();
    }

    /**
     * 将导入模板转为可选项
     *
     * @param template 导入模板
     * @param file     模板样例文件，无样例或不可读取时为空
     * @return {@link SysAvailableTemplateVO} 可选模板
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private SysAvailableTemplateVO availableImport(SysFileTemplate template, SysFile file) {
        ImportTemplateConfig config = ImportTemplateConfig.parse(template.getConfig());
        ImportPurpose purpose = importerRegistry.findPurpose(
            template.getBusinessModule(), template.getBusinessType(), config.purpose()).orElse(null);
        return sysFileTemplateAssembler.toAvailableImport(template, file, config, purpose);
    }

    /**
     * 按模板所属工作区分别批量读取平台和当前租户的文件
     *
     * @param templates 模板列表
     * @return {@link Map} 文件 ID 到文件实体的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private Map<Long, SysFile> availableFiles(List<SysFileTemplate> templates) {
        List<Long> platformIds = templates.stream()
            .filter(SysFileTemplate::isPlatform)
            .map(SysFileTemplate::getFileId)
            .filter(Objects::nonNull)
            .toList();
        List<Long> tenantIds = templates.stream()
            .filter(template -> !template.isPlatform())
            .map(SysFileTemplate::getFileId)
            .filter(Objects::nonNull)
            .toList();
        Map<Long, SysFile> files = new HashMap<>();
        if (!platformIds.isEmpty()) {
            files.putAll(sysFileService.getInternalFileMap(platformIds, null));
        }
        if (!tenantIds.isEmpty()) {
            files.putAll(sysFileService.getInternalFileMap(tenantIds, UserContextHolder.tenantId()));
        }
        return files;
    }

    /**
     * 组装模板快照，草稿预览不要求格式已启用
     *
     * @param exporter     业务的导出器
     * @param group        同编码同语言的一组记录
     * @param formats      要生成的格式
     * @param localeCode   文档语言编码
     * @param brand        本次品牌覆盖，可为空
     * @param customFields 本次自定义字段，可为空
     * @param draft        是否为草稿预览
     * @return {@link TemplateSnapshotDTO} 生成所需的完整输入
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private TemplateSnapshotDTO buildSnapshot(Exporter<?> exporter, List<SysFileTemplate> group,
                                              Collection<FileFormat> formats, String localeCode,
                                              TemplateBrandDTO brand, Map<String, Object> customFields,
                                              boolean draft) {
        // 1. 检查业务记录键是否与保留名称冲突，并核对目标语言下选中的格式
        assertValidRecordKey(exporter);
        Map<FileFormat, SysFileTemplate> byFormat = group.stream()
            .collect(Collectors.toMap(SysFileTemplate::getFileFormat, Function.identity(), (left, _) -> left,
                () -> new EnumMap<>(FileFormat.class)));
        if (ObjectUtils.isEmpty(formats)) {
            throw BizException.i18n("export.format.invalid");
        }
        List<SysFileTemplate> selected = formats.stream().distinct().map(format -> {
            SysFileTemplate record = format == null ? null : byFormat.get(format);
            if (record == null || (!draft && !CommonStatus.ENABLED.matches(record.getStatus()))) {
                throw BizException.i18n("export.format.invalid");
            }
            return record;
        }).toList();

        // 2. 读取所选格式的模板原件，生成 PDF 时还要读取源模板
        FileFormat pdfSource = selected.stream()
            .filter(record -> record.getFileFormat() == FileFormat.PDF)
            .map(record -> ExportTemplateConfig.parse(record.getConfig()).source())
            .findFirst()
            .orElse(null);
        Map<FileFormat, byte[]> sources = new EnumMap<>(FileFormat.class);
        for (SysFileTemplate record : selected) {
            FileFormat sourceFormat = record.getFileFormat() == FileFormat.PDF ? pdfSource : record.getFileFormat();
            SysFileTemplate sourceRecord = sourceFormat == null ? null : byFormat.get(sourceFormat);
            if (sourceRecord == null) {
                throw BizException.i18n("file.template.source.invalid");
            }
            sources.computeIfAbsent(sourceFormat, _ -> read(sourceRecord, draft));
        }

        // 3. 合并并校验自定义字段，按文档语言翻译字段标签后保存到快照
        Map<String, Object> custom = new LinkedHashMap<>();
        exporter.customFields().keySet().forEach(key -> custom.put(key, null));
        Optional.ofNullable(byFormat.get(pdfSource))
            .map(record -> ExportTemplateConfig.parse(record.getConfig()).customFields())
            .ifPresent(custom::putAll);
        selected.forEach(record -> Optional.ofNullable(ExportTemplateConfig.parse(record.getConfig()).customFields())
            .ifPresent(custom::putAll));
        Optional.ofNullable(customFields).ifPresent(custom::putAll);
        custom.forEach((key, value) -> {
            Class<?> declared = exporter.customFields().get(key);
            if (declared == null || (value != null && !declared.isInstance(value))) {
                throw BizException.i18n("file.template.field.unknown", key);
            }
        });

        TemplatePageDTO page = Optional.ofNullable(byFormat.get(FileFormat.HTML))
            .map(record -> ExportTemplateConfig.parse(record.getConfig()).page())
            .orElse(null);

        Map<FileFormat, Integer> versions = new EnumMap<>(FileFormat.class);
        selected.forEach(record -> versions.put(record.getFileFormat(),
            Objects.requireNonNullElse(record.getVersion(), 0)));
        SysFileTemplate first = group.getFirst();
        Locale docLocale = LocaleUtils.parse(localeCode);

        return TemplateSnapshotDTO.builder()
            .businessModule(first.getBusinessModule())
            .businessType(first.getBusinessType())
            .code(first.getCode())
            .name(sysFileTemplateAssembler.translate(first.getName(), docLocale))
            .locale(localeCode)
            .page(page)
            .pdfSource(pdfSource)
            .versions(versions)
            .sources(sources)
            .brand(brand(brand))
            .custom(custom)
            .labels(exportModelBuilder.labels(exporter, docLocale))
            .businessName(businessLabel(first.getBusinessModule(), first.getBusinessType(), docLocale))
            .archiveFile(selected.stream().anyMatch(record -> FlagUtils.isTrue(record.getArchiveFile())))
            .build();
    }

    /**
     * 按模板类型检查配置和内容，单据模板用示例数据校验占位符，数据模板校验列配置、公式锁定和时间范围
     *
     * @param template 待保存的记录
     * @param group    本工作区同编码同语言的其他记录
     * @throws BizException 配置不合法或占位符有误时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private void validate(SysFileTemplate template, List<SysFileTemplate> group) {
        if (template.isImport()) {
            validateImport(template);
            return;
        }
        Exporter<?> exporter = exporterRegistry.require(template.getBusinessModule(), template.getBusinessType());
        assertValidRecordKey(exporter);
        if (template.isDataset()) {
            validateDataset(template, exporter);
            return;
        }

        List<SysFileTemplate> draftGroup = withDraft(group, template);
        validateDocument(template, draftGroup);
        if (template.getFileFormat() != FileFormat.PDF) {
            renderExample(exporter, draftGroup, template.getFileFormat(), template.getLocale(), null);
        }
    }

    /**
     * 检查导入用途、文件格式、数量和大小限制、行数上限、表头行号及可选的样例文件
     *
     * @param template 待保存的导入模板
     * @throws BizException 用途未声明或参数越界时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private void validateImport(SysFileTemplate template) {
        // 1. 检查业务是否支持所选导入用途和文件格式
        if (template.getFileFormat() != null) {
            throw BizException.i18n("file.template.source.invalid");
        }
        ImportTemplateConfig config = ImportTemplateConfig.parse(template.getConfig());
        if (StringUtils.isBlank(config.purpose())) {
            throw BizException.i18n("import.importer.invalid");
        }
        ImportPurpose purpose = importerRegistry.findPurpose(
                template.getBusinessModule(), template.getBusinessType(), config.purpose())
            .orElseThrow(() -> BizException.i18n("import.importer.invalid"));

        List<FileFormat> allowed = config.effectiveAllowedFormats();
        if (allowed.isEmpty() || !new HashSet<>(purpose.supportedFormats()).containsAll(allowed)) {
            throw BizException.i18n("file-template.import.format.invalid");
        }
        // 2. 校验文件数量、单个文件大小、单次导入行数和表头行号
        Integer purposeMaxFiles = purpose.maxFiles();
        Integer maxFiles = config.maxFiles();
        boolean maxFilesInvalid = maxFiles == null
            ? purposeMaxFiles != null
            : maxFiles < 1 || (purposeMaxFiles != null && maxFiles > purposeMaxFiles);
        if (maxFilesInvalid) {
            throw BizException.i18n("file-template.import.max-files.invalid");
        }
        int maxFileMb = config.effectiveMaxFileMb();
        if (maxFileMb < ImportTemplateConfig.MIN_MAX_FILE_MB || maxFileMb > ImportTemplateConfig.MAX_MAX_FILE_MB) {
            throw BizException.i18n("file-template.import.max-file-mb.invalid");
        }
        boolean tabular = allowed.contains(FileFormat.XLSX) || allowed.contains(FileFormat.CSV);
        Integer maxRows = config.maxRows();
        if (maxRows == null ? tabular : maxRows < ImportTemplateConfig.MIN_MAX_ROWS) {
            throw BizException.i18n("file-template.import.max-rows.invalid");
        }
        int headerRow = config.effectiveHeaderRow();
        if (headerRow < ImportTemplateConfig.MIN_HEADER_ROW || headerRow > ImportTemplateConfig.MAX_HEADER_ROW) {
            throw BizException.i18n("file-template.import.header-row.invalid");
        }

        // 3. 如有样例文件，确认文件可用且扩展名符合要求
        if (template.hasFile()) {
            SysFile file = usableFile(template);
            if (file == null || allowed.stream()
                .noneMatch(fmt -> Strings.CI.endsWith(file.getOriginalName(), Chars.DOT + fmt.extension()))) {
                throw BizException.i18n("file.template.source.invalid");
            }
        }
    }

    /**
     * 校验单据模板内容，PDF 必须引用同编码、同语言下已有的源格式
     *
     * @param template 待保存的记录
     * @param group    包含当前记录的同编码、同语言模板组
     * @throws BizException 不符合格式或源格式规则时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private void validateDocument(SysFileTemplate template, List<SysFileTemplate> group) {
        // 1. 检查单据模板的文件格式，单据模板不支持 CSV
        FileFormat format = template.getFileFormat();
        ExportTemplateConfig config = ExportTemplateConfig.parse(template.getConfig());
        if (format == null || format == FileFormat.CSV) {
            throw BizException.i18n("export.format.invalid");
        }

        // 2. 按格式检查关联文件、HTML 页眉页脚或 PDF 对应的同语言源模板
        switch (format) {
            case XLSX, DOCX -> {
                if (!template.hasFile() || StringUtils.isNotEmpty(config.html())) {
                    throw BizException.i18n("file.template.source.invalid");
                }
                requireUsableFile(template);
            }
            case HTML -> {
                if (template.hasFile() || StringUtils.isBlank(config.html())) {
                    throw BizException.i18n("file.template.source.invalid");
                }
                assertPage(config.page());
            }
            case PDF -> {
                boolean sourceMaintained = config.source() != null && config.source() != FileFormat.PDF
                    && config.source() != FileFormat.CSV
                    && group.stream().anyMatch(record -> record.getFileFormat() == config.source());
                if (template.hasFile() || !sourceMaintained) {
                    throw BizException.i18n("file.template.source.invalid");
                }
            }
            default -> throw BizException.i18n("export.format.invalid");
        }
    }

    /**
     * 核对 XLSX 或 CSV 模板的占位符和列配置，公式列及其引用的列必须保持锁定
     *
     * @param template 待保存的数据模板
     * @param exporter 业务导出器
     * @throws BizException 文件缺失、存在未声明占位符、锁定列被解除或时间字段不合法时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private void validateDataset(SysFileTemplate template, Exporter<?> exporter) {
        // 1. 确认模板为 XLSX 或 CSV，并检查文件是否可用
        FileFormat format = template.getFileFormat();
        if ((format != FileFormat.XLSX && format != FileFormat.CSV) || !template.hasFile()) {
            throw BizException.i18n("file.template.source.invalid");
        }
        SysFile file = requireUsableFile(template);

        // 2. 识别占位符和锁定列，拒绝无效模板、隐藏字段或导出器未声明的字段
        Set<String> knownPaths = exportModelBuilder.variables(exporter).keySet();
        SysDatasetInspectVO inspected = DatasetTemplateInspector.inspect(file.getOriginalName(),
            read(template, true), knownPaths);
        if (!inspected.unknownPlaceholders().isEmpty()) {
            throw BizException.i18n("file.template.field.unknown", inspected.unknownPlaceholders().getFirst());
        }
        if (inspected.columns().isEmpty() || inspected.headerRow() == null) {
            throw BizException.i18n("file-template.dataset.invalid");
        }

        // 3. 核对列配置、默认时间字段和跨度上限，确保公式列和引用列仍处于锁定状态
        DatasetTemplateConfig config = DatasetTemplateConfig.parse(template.getConfig());
        if (config.columns().isEmpty()) {
            throw BizException.i18n("file-template.dataset.columns.required");
        }
        Map<String, ExportDatasetColumnDTO> inspectedByKey = inspected.columns().stream()
            .collect(Collectors.toMap(ExportDatasetColumnDTO::key, Function.identity(), (first, _) -> first));
        Set<String> seenKeys = new HashSet<>();
        for (ExportDatasetColumnDTO column : config.columns()) {
            if (column == null || StringUtils.isAnyBlank(column.key(), column.header())
                || !seenKeys.add(column.key()) || !inspectedByKey.containsKey(column.key())) {
                throw BizException.i18n("file-template.dataset.columns.invalid");
            }
            ExportDatasetColumnDTO inspectedColumn = inspectedByKey.get(column.key());
            if (inspectedColumn.locked() && (!column.locked() || column.optional() || !column.defaultSelected())) {
                throw BizException.i18n("file-template.dataset.columns.locked");
            }
        }
        if (seenKeys.size() != inspectedByKey.size()) {
            throw BizException.i18n("file-template.dataset.columns.invalid");
        }

        if (StringUtils.isNotBlank(config.timeField())) {
            boolean declared = exporter.timeFields().stream()
                .anyMatch(field -> Objects.equals(field.key(), config.timeField()));
            if (!declared) {
                throw BizException.i18n("file-template.dataset.time-field.invalid");
            }
        }
        if (config.maxSpanDays() != null && config.maxSpanDays() < 1) {
            throw BizException.i18n("file-template.dataset.max-span-days.invalid");
        }
    }

    /**
     * 打印设置的纸张和边距须在允许范围内
     *
     * @param page 打印设置，可为空
     * @throws BizException 超出范围时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private static void assertPage(TemplatePageDTO page) {
        if (page == null) {
            return;
        }
        if (!PAPERS.contains(page.paper())
            || page.marginTop() < 0 || page.marginTop() > MAX_MARGIN_MM
            || page.marginBottom() < 0 || page.marginBottom() > MAX_MARGIN_MM) {
            throw BizException.i18n("file.template.source.invalid");
        }
    }

    /**
     * 校验预览水印参数，允许旋转角度为 0、30 或 45
     *
     * @param watermark 水印参数，可为空
     * @throws BizException 旋转角度不在允许范围时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static void assertValidWatermark(WatermarkDTO watermark) {
        if (watermark != null && !watermark.hasValidAngle()) {
            throw BizException.i18n("file-template.watermark.angle.invalid");
        }
    }

    /**
     * 用示例数据按指定语言生成单据预览，PDF 可加水印
     *
     * @param exporter  业务的导出器
     * @param group     编码和语言相同的一组模板记录
     * @param format    目标格式
     * @param locale    目标语言编码
     * @param watermark PDF 水印参数，可为空
     * @return {@code byte[]} 填充后的文件字节
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private byte[] renderExample(Exporter<?> exporter, List<SysFileTemplate> group, FileFormat format,
                                 String locale, WatermarkDTO watermark) {
        TemplateSnapshotDTO snapshot = buildSnapshot(exporter, group, List.of(format), locale, null, null, true);
        Locale docLocale = LocaleUtils.parse(snapshot.locale());
        return I18nUtils.callWithLocale(docLocale, () -> {
            Map<String, Object> exampleData = exportModelBuilder.buildExample(exporter, UserContextHolder.zoneId(), docLocale);
            String recordNo = extractRecordNo(exporter, docLocale);
            byte[] rendered = templateRenderer.renderFormat(format, snapshot, model(snapshot, exampleData, recordNo),
                new EnumMap<>(FileFormat.class), docLocale);
            if (format == FileFormat.PDF && watermark != null && watermark.hasText()) {
                return gotenbergClient.protect(rendered, watermark, null);
            }
            return rendered;
        });
    }

    /**
     * 用示例数据预览数据模板，XLSX 填入示例行，CSV 按所选列生成样例
     *
     * @param draft    编辑中的数据模板草稿
     * @param exporter 业务导出器
     * @return {@code byte[]} 预览文件字节
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private byte[] renderDatasetExample(SysFileTemplate draft, Exporter<?> exporter) {
        Locale docLocale = LocaleUtils.parse(draft.getLocale());
        DatasetTemplateConfig config = DatasetTemplateConfig.parse(draft.getConfig());
        return I18nUtils.callWithLocale(docLocale, () -> {
            // 1. 按文档语言生成示例数据，CSV 直接输出样例文本
            Map<String, Object> exampleData = exportModelBuilder.buildExample(exporter, UserContextHolder.zoneId(), docLocale);
            if (draft.getFileFormat() == FileFormat.CSV) {
                return renderCsvExample(config, exampleData);
            }
            // 2. XLSX 预览和导出共用表头和页脚，明细行使用示例数据
            Map<String, Object> data = datasetModel(exporter, docLocale);
            data.put(RECORDS_FIELD, Collections.nCopies(LIST_EXAMPLE_SIZE, exampleData));
            return templateRenderer.render(FileFormat.XLSX, read(draft, true), data);
        });
    }

    /**
     * 按数据模板的列顺序生成带 UTF-8 BOM 的 CSV 样例
     *
     * @param config      数据模板配置
     * @param exampleData 示例记录数据
     * @return {@code byte[]} CSV 文件字节
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static byte[] renderCsvExample(DatasetTemplateConfig config, Map<String, Object> exampleData) {
        StringBuilder csv = new StringBuilder(Utf8Utils.BOM);
        List<ExportDatasetColumnDTO> columns = config.columns();
        List<String> headers = columns.stream().map(ExportDatasetColumnDTO::header).toList();
        csv.append(CsvUtils.joinRow(headers)).append('\n');
        List<Object> rowValues = columns.stream()
            .map(col -> MapPathUtils.readPath(exampleData, col.key()))
            .toList();
        String exampleLine = CsvUtils.joinRow(rowValues);
        for (int i = 0; i < LIST_EXAMPLE_SIZE; i++) {
            csv.append(exampleLine).append('\n');
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 按格式读取一条记录的模板原件：HTML 取配置中的正文，其余格式取模板文件
     *
     * @param template 模板记录
     * @param draft    是否为草稿，草稿可使用编辑人本次上传、尚未绑定的文件
     * @return {@code byte[]} 原件内容
     * @throws BizException 原件缺失、格式不符或超过大小上限时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private byte[] read(SysFileTemplate template, boolean draft) {
        FileFormat format = template.getFileFormat();
        if (format == FileFormat.HTML) {
            String html = ExportTemplateConfig.parse(template.getConfig()).html();
            if (StringUtils.isNotBlank(html)) {
                return html.getBytes(StandardCharsets.UTF_8);
            }
        } else if (template.hasFile()) {
            SysFile file = draft ? usableFile(template) : boundFile(template);
            String extension = format == null ? null : Chars.DOT + format.extension();
            if (file == null || (extension != null && !Strings.CI.endsWith(file.getOriginalName(), extension))) {
                throw BizException.i18n("file.template.source.invalid");
            }
            return read(sysFileService.openInternal(file));
        }
        throw BizException.i18n("file.template.source.invalid");
    }

    /**
     * 在大小上限内读取文件，并核对实际长度与登记大小一致
     *
     * @param file 文件，读取后关闭
     * @return {@code byte[]} 文件内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private static byte[] read(FileContentDTO file) {
        try (file) {
            if (file.size() < 0 || file.size() > MAX_SOURCE_BYTES) {
                throw BizException.i18n("file.template.source.invalid");
            }
            byte[] bytes = file.stream().readNBytes(Math.toIntExact(file.size()) + 1);
            if (bytes.length != file.size()) {
                throw BizException.i18n("file.template.source.invalid");
            }
            return bytes;
        } catch (IOException ex) {
            throw BizException.i18n("file.template.source.invalid");
        }
    }

    /**
     * 已保存记录的模板文件，按记录所属工作区读取，并核对文件归属这条记录
     *
     * @param template 模板记录
     * @return {@link SysFile} 文件，不可读取或不属于这条记录时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private SysFile boundFile(SysFileTemplate template) {
        SysFile file = DataScopeContextHolder.callUnscoped(
            () -> sysFileService.getInternalFile(template.getFileId(), template.getTenantId()));
        var type = SystemFileTypes.TEMPLATE;
        return file != null && file.isAttachedTo(type.module(), type.type(), template.getId()) ? file : null;
    }

    /**
     * 编辑中可用的模板文件：已归属这条记录，或是编辑人本次上传、尚未绑定的本工作区文件
     *
     * @param template 编辑中的记录
     * @return {@link SysFile} 文件，不可用时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private SysFile usableFile(SysFileTemplate template) {
        if (template.getId() != null) {
            SysFile bound = boundFile(template);
            if (bound != null) {
                return bound;
            }
        }
        SysFile file = sysFileService.getInternalFile(template.getFileId(), UserContextHolder.tenantId());
        boolean uploadedByEditor = file != null && file.isUnbound()
            && Objects.equals(file.getCreatedBy(), UserContextHolder.userId());
        if (!uploadedByEditor) {
            return null;
        }
        return file;
    }

    /**
     * 校验模板文件可用且扩展名与格式相符，并返回对应文件元数据
     *
     * @param template 编辑中的记录
     * @return {@link SysFile} 可用的模板文件实体
     * @throws BizException 文件不可用或格式不符时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private SysFile requireUsableFile(SysFileTemplate template) {
        SysFile file = usableFile(template);
        FileFormat format = template.getFileFormat();
        if (file == null || (format != null
            && !Strings.CI.endsWith(file.getOriginalName(), Chars.DOT + format.extension()))) {
            throw BizException.i18n("file.template.source.invalid");
        }
        return file;
    }

    /**
     * 复制继承记录的模板文件到本工作区，返回尚未绑定的新文件
     *
     * @param source 继承的记录
     * @return {@link Long} 新文件 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private Long copyFile(SysFileTemplate source) {
        SysFile file = boundFile(source);
        if (file == null) {
            throw BizException.i18n("file.template.file-missing");
        }
        byte[] bytes = read(source, false);
        return DataScopeContextHolder.callUnscoped(() -> sysFileService.create(
                SysFileUploadDTO.builder().name(file.getOriginalName()).build(), new ByteArrayInputStream(bytes)))
            .getId();
    }

    /**
     * 本工作区可继承的一组：租户工作区取平台同编码的一组，平台工作区没有可继承的模板
     *
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @param templateType   模板类型
     * @param code           模板编码
     * @return {@link List} 可继承的记录，没有时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private List<SysFileTemplate> inheritedGroup(String businessModule, String businessType,
                                                 FileTemplateType templateType, String code) {
        if (UserContextHolder.tenantId() == null) {
            return List.of();
        }
        return sysFileTemplateRepository.findGroup(null, businessModule, businessType, templateType, code, null);
    }

    /**
     * 校验成员快照无空项、无重复 ID 且版本号非负，返回 ID 到版本的映射
     *
     * @param members 提交的成员版本列表
     * @return {@link Map} 记录 ID 到版本号的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static Map<Long, Integer> indexUniqueMembers(List<IdVersionDTO> members) {
        Map<Long, Integer> indexed = new LinkedHashMap<>(members.size());
        for (IdVersionDTO item : members) {
            int version = VersionChecks.requireVersion(item.version());
            if (indexed.putIfAbsent(item.id(), version) != null) {
                throw BizException.i18n(ResultCode.BAD_REQUEST, "common.id.duplicate");
            }
        }
        return indexed;
    }

    /**
     * 校验数据库中同组模板的数量、ID 和版本号与请求一致
     *
     * @param actual   数据库读取到的成员列表
     * @param expected 客户端提交的成员 ID 到版本映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static void assertMembersMatch(List<SysFileTemplate> actual, Map<Long, Integer> expected) {
        if (actual.size() != expected.size()) {
            throw BizException.of(ResultCode.CONCURRENT_UPDATE);
        }
        for (SysFileTemplate member : actual) {
            Integer expectedVersion = expected.get(member.getId());
            if (expectedVersion == null || !Objects.equals(member.getVersion(), expectedVersion)) {
                throw BizException.of(ResultCode.CONCURRENT_UPDATE);
            }
        }
    }

    /**
     * 当前工作区中与本条记录编码和语言相同的其他记录
     *
     * @param template 模板记录
     * @return {@link List} 同编码同语言的其他记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private List<SysFileTemplate> workspaceGroup(SysFileTemplate template) {
        return sysFileTemplateRepository.findGroup(UserContextHolder.tenantId(), template.getBusinessModule(),
                template.getBusinessType(), template.getTemplateType(), template.getCode(), template.getLocale())
            .stream()
            .filter(other -> !Objects.equals(other.getId(), template.getId())
                && other.getFileFormat() != template.getFileFormat())
            .toList();
    }

    /**
     * 一组记录中加入草稿，草稿替换同格式的已保存记录
     *
     * @param group 同编码同语言的其他记录
     * @param draft 草稿
     * @return {@link List} 含草稿的一组，草稿在最前
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private static List<SysFileTemplate> withDraft(List<SysFileTemplate> group, SysFileTemplate draft) {
        return Stream.concat(Stream.of(draft), group.stream()
            .filter(other -> other.getFileFormat() != draft.getFileFormat())).toList();
    }

    /**
     * 把修改请求写入记录并按模板类型重组配置 JSON
     *
     * @param template 已读取的记录
     * @param dto      修改请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private void applyUpdate(SysFileTemplate template, SysFileTemplateUpdateDTO dto) {
        sysFileTemplateAssembler.updateEntity(dto, template);
        template.setConfig(buildConfigJson(template.getTemplateType(), template.getFileFormat(), dto));
    }

    /**
     * 按新建请求组装对应模板类型的配置 JSON
     *
     * @param templateType 模板类型
     * @param format       文件格式
     * @param dto          新建或预览请求
     * @return {@link String} 配置 JSON
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private String buildConfigJson(FileTemplateType templateType, FileFormat format, SysFileTemplateCreateDTO dto) {
        return switch (templateType) {
            case IMPORT -> sysFileTemplateAssembler.toImportConfig(dto).toJson();
            case DATASET -> sysFileTemplateAssembler.toDatasetConfig(dto).toJson();
            case DOCUMENT -> buildDocumentConfigJson(format, dto.source(), dto.html(), dto.page(),
                dto.customFields());
        };
    }

    /**
     * 按修改请求组装对应模板类型的配置 JSON
     *
     * @param templateType 模板类型
     * @param format       文件格式
     * @param dto          修改请求
     * @return {@link String} 配置 JSON
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private String buildConfigJson(FileTemplateType templateType, FileFormat format, SysFileTemplateUpdateDTO dto) {
        return switch (templateType) {
            case IMPORT -> sysFileTemplateAssembler.toImportConfig(dto).toJson();
            case DATASET -> sysFileTemplateAssembler.toDatasetConfig(dto).toJson();
            case DOCUMENT -> buildDocumentConfigJson(format, dto.source(), dto.html(), dto.page(),
                dto.customFields());
        };
    }

    /**
     * 按单据格式组装配置 JSON，只保留当前格式关联字段
     *
     * @param format       格式
     * @param source       PDF 源格式
     * @param html         HTML 正文
     * @param page         HTML 打印设置
     * @param customFields 自定义字段默认值
     * @return {@link String} 配置 JSON
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static String buildDocumentConfigJson(FileFormat format, FileFormat source, String html,
                                                  TemplatePageDTO page, Map<String, Object> customFields) {
        ExportTemplateConfig.ExportTemplateConfigBuilder builder = ExportTemplateConfig.builder()
            .customFields(customFields);
        if (format == FileFormat.HTML) {
            builder.html(html).page(page);
        } else if (format == FileFormat.PDF) {
            builder.source(source);
        }
        return builder.build().toJson();
    }

    /**
     * 检查业务是否已注册该模板类型所需的导入器或导出器
     *
     * @param templateType   模板类型
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @throws BizException 业务未登记对应能力时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private void assertBusiness(FileTemplateType templateType, String businessModule, String businessType) {
        boolean available = switch (templateType) {
            case DOCUMENT, DATASET -> exporterRegistry.find(businessModule, businessType).isPresent();
            case IMPORT -> !importerRegistry.listPurposes(businessModule, businessType).isEmpty();
        };
        if (!available) {
            throw BizException.i18n("file.template.business-invalid");
        }
    }

    /**
     * 校验导出器声明的 recordKey 未占用保留顶层键（brand、custom、records、label、meta）
     *
     * @param exporter 业务导出器
     * @throws BizException recordKey 非法时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static void assertValidRecordKey(Exporter<?> exporter) {
        String key = exporter.recordKey();
        if (StringUtils.isBlank(key) || FORBIDDEN_RECORD_KEYS.contains(key)) {
            throw BizException.i18n("file-template.record-key.invalid");
        }
    }

    /**
     * 确定新模板的语言编码，导入模板固定使用 zh-CN，单据和数据模板须使用支持的语言
     *
     * @param templateType 模板类型
     * @param requested    请求传入语言
     * @return {@link String} 规范化语言编码
     * @throws BizException 语言不受支持或缺失时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static String normalizeCreateLocale(FileTemplateType templateType, String requested) {
        String trimmed = StringUtils.trimToNull(requested);
        if (templateType == FileTemplateType.IMPORT) {
            if (trimmed != null && !LocaleUtils.DEFAULT_TAG.equals(trimmed)) {
                throw BizException.i18n("file-template.locale.invalid");
            }
            return LocaleUtils.DEFAULT_TAG;
        }
        return normalizeQueryLocale(trimmed);
    }

    /**
     * 校验并返回受支持的模板语言编码
     *
     * @param requested 请求传入语言
     * @return {@link String} 规范化语言编码
     * @throws BizException 语言不受支持或为空时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static String normalizeQueryLocale(String requested) {
        String trimmed = StringUtils.trimToNull(requested);
        if (trimmed == null || !LocaleUtils.SUPPORTED_TAGS.contains(trimmed)) {
            throw BizException.i18n("file-template.locale.invalid");
        }
        return trimmed;
    }

    /**
     * 按 ID 查找当前工作区生效的记录，租户覆盖某个编码后不能再用 ID 读取同编码的平台模板
     *
     * @param tenantId   工作区租户，平台为 null
     * @param templateId 模板 ID
     * @return {@link SysFileTemplate} 生效记录，不存在或已被覆盖时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private SysFileTemplate findEffectiveById(Long tenantId, Long templateId) {
        if (templateId == null) {
            return null;
        }
        SysFileTemplate own = sysFileTemplateRepository.findById(tenantId, templateId);
        if (own != null || tenantId == null) {
            return own;
        }
        SysFileTemplate platform = sysFileTemplateRepository.findById(null, templateId);
        if (platform == null) {
            return null;
        }
        if (sysFileTemplateRepository.existsGroup(tenantId, platform.getBusinessModule(),
            platform.getBusinessType(), platform.getTemplateType(), platform.getCode())) {
            return null;
        }
        return platform;
    }

    /**
     * 读取本工作区的模板，平台工作区只能读平台模板，租户工作区只能读本租户模板
     *
     * @param id 模板 ID
     * @return {@link SysFileTemplate} 模板
     * @throws BizException 模板不存在或不属于当前工作区时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private SysFileTemplate requireOwn(Long id) {
        SysFileTemplate template = sysFileTemplateRepository.findById(UserContextHolder.tenantId(), id);
        if (template == null) {
            throw BizException.i18n(ResultCode.NOT_FOUND, "file.template.not-found");
        }
        return template;
    }

    /**
     * 打开模板文件；平台模板的文件属于平台工作区，按模板所属工作区读取
     *
     * @param template 模板
     * @return {@link FileContentDTO} 文件流，由调用方关闭
     * @throws BizException 模板文件已不可读取时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private FileContentDTO openFile(SysFileTemplate template) {
        SysFile file = sysFileService.getInternalFile(template.getFileId(), template.getTenantId());
        if (file == null) {
            log.warn("模板文件不可读取: templateId={}, fileId={}", template.getId(), template.getFileId());
            throw BizException.i18n("file.template.file-missing");
        }
        return sysFileService.openInternal(file);
    }

    /**
     * 合并本次导出采用的公司名称、Logo 和页脚
     *
     * @param overrides 本次逐字段覆盖的值，可为空
     * @return {@link Map} 公司名称、页脚和可内嵌的 Logo
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private Map<String, Object> brand(TemplateBrandDTO overrides) {
        // 1. 合并本次品牌设置，未指定公司名时优先使用消息设置中的公司名，其次使用租户名称
        Long tenantId = UserContextHolder.tenantId();
        MessageSetting setting = sysSettingValueService.getMessageSetting(tenantId);
        String name = setting.emailCompanyName();
        if (StringUtils.isBlank(name) && tenantId != null) {
            var company = sysTenantRepository.findById(tenantId);
            name = company == null ? null : company.getName();
        }

        Optional<TemplateBrandDTO> requested = Optional.ofNullable(overrides);
        Long requestedLogoId = requested.map(TemplateBrandDTO::logoFileId).orElse(null);
        Map<String, Object> brand = new HashMap<>();
        brand.put("logoDataUri", null);
        brand.put("logoFileId", ObjectUtils.getIfNull(requestedLogoId, setting::emailLogoFileId));
        brand.put("companyName", requested.map(TemplateBrandDTO::companyName).orElse(name));
        brand.put("footer", requested.map(TemplateBrandDTO::footer).orElseGet(setting::emailFooter));

        // 2. 读取本次指定的 Logo 或默认 Logo，校验图片 MIME 类型后转为 Data URI
        FileContentDTO logo = requestedLogoId != null
            ? sysFileService.getContent(requestedLogoId, null)
            : Optional.ofNullable(sysFileService.getMessageLogo(setting, tenantId))
            .map(sysFileService::openInternal)
            .orElse(null);
        if (logo != null) {
            String mime = logo.mimeType();
            byte[] bytes = read(logo);
            if (!MessageSetting.isEmailLogoType(mime)) {
                throw BizException.i18n("export.logo.invalid");
            }
            brand.put("logoDataUri", "data:%s;base64,%s".formatted(mime, Base64.getEncoder().encodeToString(bytes)));
        }
        return brand;
    }

    /**
     * 将模板转为包含文件名、文件大小和对应类型配置的视图对象
     *
     * @param templates 模板记录
     * @return {@link List} 模板视图，顺序不变
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private List<SysFileTemplateVO> toVOs(List<SysFileTemplate> templates) {
        Map<Long, SysFile> files = availableFiles(templates);
        return templates.stream()
            .map(template -> {
                SysFile file = template.hasFile() ? files.get(template.getFileId()) : null;
                return switch (template.getTemplateType()) {
                    case IMPORT -> {
                        ImportTemplateConfig importConfig = ImportTemplateConfig.parse(template.getConfig());
                        ImportPurpose purpose = StringUtils.isBlank(importConfig.purpose()) ? null
                            : importerRegistry.findPurpose(template.getBusinessModule(),
                            template.getBusinessType(), importConfig.purpose()).orElse(null);
                        yield sysFileTemplateAssembler.toVO(template, file, null, importConfig, null, purpose);
                    }
                    case DATASET -> sysFileTemplateAssembler.toVO(template, file, null, null,
                        DatasetTemplateConfig.parse(template.getConfig()), null);
                    case DOCUMENT -> sysFileTemplateAssembler.toVO(template, file,
                        ExportTemplateConfig.parse(template.getConfig()), null, null, null);
                };
            })
            .toList();
    }

    /**
     * 在编码、名称、说明和导入用途中查找关键词，忽略大小写
     *
     * @param vo      模板视图
     * @param keyword 关键词
     * @return {@code boolean} 任意关键信息包含关键词时为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static boolean matchesKeyword(SysFileTemplateVO vo, String keyword) {
        return Strings.CI.contains(vo.code(), keyword)
            || Strings.CI.contains(vo.name(), keyword)
            || Strings.CI.contains(vo.displayName(), keyword)
            || Strings.CI.contains(vo.description(), keyword)
            || Strings.CI.contains(vo.displayDescription(), keyword)
            || Strings.CI.contains(vo.purpose(), keyword)
            || Strings.CI.contains(vo.purposeName(), keyword);
    }

    /**
     * 按语言获取业务在 file_business_source 字典中的显示名称
     *
     * @param businessModule 业务模块
     * @param businessType   业务类型
     * @param locale         目标语言
     * @return {@link String} 本地化业务名称，无字典记录时回退模块:类型编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private String businessLabel(String businessModule, String businessType, Locale locale) {
        String code = businessModule + Chars.COLON + businessType;
        return Objects.requireNonNullElse(sysDictApi.getLabel(FILE_BUSINESS_SOURCE_DICT, code, locale), code);
    }

    /**
     * 翻译导出器声明的可选时间字段名称
     *
     * @param exporter 业务导出器
     * @param locale   目标语言
     * @return {@link List} 本地化后的时间字段清单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private List<ExportTimeFieldDTO> translateTimeFields(Exporter<?> exporter, Locale locale) {
        return exporter.timeFields().stream()
            .map(field -> new ExportTimeFieldDTO(field.key(),
                sysFileTemplateAssembler.translate(field.label(), locale)))
            .toList();
    }

    /**
     * 旧模板可能保留已停用或已删除的字段，业务列只允许使用当前可见的变量，公式列不受影响
     *
     * @param exporter 业务导出器
     * @return {@link Predicate} 当前用户可使用的列
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private Predicate<String> visibleColumn(Exporter<?> exporter) {
        String prefix = exporter.recordKey() + Chars.DOT;
        Set<String> paths = exportModelBuilder.variables(exporter).keySet();
        return key -> {
            String path = Strings.CS.removeStart(key, RECORDS_FIELD + Chars.DOT);
            return StringUtils.isNotBlank(path) && (!path.startsWith(prefix) || paths.contains(path));
        };
    }

    /**
     * 校验待导出的数据列中不包含当前用户无权查看的固定或动态字段
     *
     * @param exporter 业务导出器
     * @param columns  已选导出列集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public void assertVisibleExportColumns(Exporter<?> exporter, Collection<ExportDatasetColumnDTO> columns) {
        if (ObjectUtils.isEmpty(columns)) {
            return;
        }
        Predicate<String> visible = visibleColumn(exporter);
        boolean hasHidden = columns.stream()
            .filter(Objects::nonNull)
            .map(ExportDatasetColumnDTO::key)
            .filter(StringUtils::isNotBlank)
            .anyMatch(visible.negate());
        if (hasHidden) {
            throw BizException.i18n(ResultCode.DATA_PERMISSION_DENIED, "export.data.columns.hidden");
        }
    }

    /**
     * 从导出器的示例对象中提取预览用的单据号
     *
     * @param exporter  业务导出器
     * @param docLocale 目标文档语言
     * @param <V>       导出视图类型
     * @return {@link String} 示例单号，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static <V> String extractRecordNo(Exporter<V> exporter, Locale docLocale) {
        V example = exporter.example(docLocale);
        return example == null ? null : exporter.recordNo(example);
    }
}
