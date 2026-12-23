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
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionResource;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldProtected;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.api.dict.SysDictApi;
import cn.zclabs.panova.modules.system.api.enums.CustomFieldType;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.FileTemplateType;
import cn.zclabs.panova.modules.system.api.enums.ImportScope;
import cn.zclabs.panova.modules.system.api.enums.WatermarkLayout;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportDatasetColumnDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportTimeFieldDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.WatermarkDTO;
import cn.zclabs.panova.modules.system.api.exports.spi.ExportColumn;
import cn.zclabs.panova.modules.system.api.exports.spi.Exporter;
import cn.zclabs.panova.modules.system.api.file.dto.FileContentDTO;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportContext;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportPurpose;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportResult;
import cn.zclabs.panova.modules.system.api.imports.spi.Importer;
import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;
import cn.zclabs.panova.modules.system.application.assembler.SysFileTemplateAssembler;
import cn.zclabs.panova.common.dto.IdVersionDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileTemplateAvailableQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileTemplateCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileTemplateGroupOverrideDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileTemplateGroupRestoreDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileTemplateQueryDTO;
import cn.zclabs.panova.modules.system.application.dto.file.SysFileTemplateUpdateDTO;
import cn.zclabs.panova.modules.system.application.dto.template.TemplateSnapshotDTO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysAvailableFormatVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysAvailableTemplateVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysAvailableVariantVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysExportBusinessVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysExportFieldsVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysFileTemplateVO;
import cn.zclabs.panova.modules.system.controller.vo.file.SysImportPurposeVO;
import cn.zclabs.panova.modules.system.domain.entity.SysCustomFieldDef;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.entity.SysFileTemplate;
import cn.zclabs.panova.modules.system.domain.enums.FileTemplateOrigin;
import cn.zclabs.panova.modules.system.domain.repository.SysFileTemplateRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.setting.MessageSetting;
import cn.zclabs.panova.modules.system.domain.valueobject.DatasetTemplateConfig;
import cn.zclabs.panova.modules.system.domain.valueobject.ExportTemplateConfig;
import cn.zclabs.panova.modules.system.domain.valueobject.ImportTemplateConfig;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExportModelBuilder;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExportTestOrder;
import cn.zclabs.panova.modules.system.infrastructure.exports.ExporterRegistry;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.FieldPermissionCatalog;
import cn.zclabs.panova.modules.system.infrastructure.imports.ImporterRegistry;
import cn.zclabs.panova.modules.system.infrastructure.template.GotenbergClient;
import cn.zclabs.panova.modules.system.infrastructure.template.TemplateRenderer;
import org.apache.fesod.sheet.FesodSheet;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.mockito.Answers;
import org.mockito.MockedStatic;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证导入模板的用途和格式限制、单据模板的语言匹配及 PDF 对同语言源格式的依赖
 * 同时检查数据模板的公式列锁定规则和业务页面可选的模板
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-13
 */
class SysFileTemplateServiceTest {

    /** 租户 ID */
    private static final long TENANT = 10L;

    /** 当前用户 ID */
    private static final long USER = 3L;

    /** 模拟模板仓储 */
    private final SysFileTemplateRepository repository = mock(SysFileTemplateRepository.class);

    /** 模拟文件服务 */
    private final SysFileService files = mock(SysFileService.class);

    /** 模拟字典服务 */
    private final SysDictApi dictApi = mock(SysDictApi.class);

    /** 模拟 PDF 客户端 */
    private final GotenbergClient gotenbergClient = mock(GotenbergClient.class);

    /** 模拟销售订单导出器 */
    @SuppressWarnings("unchecked")
    private final Exporter<ExportTestOrder> exporter = mock(Exporter.class);

    /** 模拟字段权限校验 */
    private final FieldPermissionAuthorizer fieldAuthorizer = mock(FieldPermissionAuthorizer.class,
        Answers.CALLS_REAL_METHODS);

    /** 被测服务 */
    private SysFileTemplateService service;

    @BeforeEach
    void setUp() {
        var messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        new I18nUtils(messages);
        LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
        WorkspaceTestSupport.enter(TENANT);
        WorkspaceTestSupport.bindUser(new UserContext(USER, "u3", "用户3", null, null, List.of(), List.of(), List.of(), null,
            null, List.of(), TENANT, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));

        when(exporter.businessModule()).thenReturn("sales");
        when(exporter.businessType()).thenReturn("order");
        when(exporter.exportPermission()).thenReturn("sls:order:export");
        when(exporter.datasetPermission()).thenReturn("sls:order:export-data");
        when(exporter.recordKey()).thenReturn("order");
        when(exporter.recordType()).thenReturn(ExportTestOrder.class);
        when(exporter.customFields()).thenReturn(Map.of("packingNote", String.class));
        when(exporter.timeFields()).thenReturn(List.of(new ExportTimeFieldDTO("createdAt", "sales.order.export.createdAt")));
        when(exporter.example()).thenReturn(ExportTestOrder.of(12L));
        when(exporter.example(any())).thenReturn(ExportTestOrder.of(12L));
        when(exporter.recordNo(any())).thenReturn("SO-12");

        when(dictApi.getLabel(eq("file_business_source"), eq("sales:order"), any()))
            .thenAnswer(inv -> {
                Locale locale = inv.getArgument(2);
                return locale != null && Locale.ENGLISH.getLanguage().equalsIgnoreCase(locale.getLanguage())
                    ? "Sales order" : "销售订单";
            });

        var settings = mock(SysSettingValueService.class);
        when(settings.getMessageSetting(any())).thenReturn(MessageSetting.defaultSetting());
        when(fieldAuthorizer.getResourceLevels(any())).thenReturn(Map.of());

        List<ImportPurpose> purposes = List.of(
            new ImportPurpose("order.create", "sales.order.import.create", ImportScope.LIST,
                List.of(FileFormat.XLSX, FileFormat.CSV), null),
            new ImportPurpose("order.attachment", "sales.order.import.attachment", ImportScope.RECORD,
                List.of(FileFormat.PDF), 3));

        service = new SysFileTemplateService(
            new ExporterRegistry(List.of(exporter)),
            new ImporterRegistry(List.of(new TestImporter(purposes))),
            mock(OperationLogRecorder.class, RETURNS_MOCKS),
            repository,
            mock(SysTenantRepository.class),
            Mappers.getMapper(SysFileTemplateAssembler.class),
            files,
            settings,
            dictApi,
            ExportTestOrder.modelBuilder(dictApi),
            gotenbergClient,
            new TemplateRenderer(gotenbergClient));
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void importTemplatesSupportOptionalSampleFileAndValidatePurposeRules() {
        doAnswer(call -> {
            call.<SysFileTemplate>getArgument(0).setId(5L);
            return null;
        }).when(repository).save(any());

        // 非表格用途可以不上传样例文件，导入模板的语言固定为 zh-CN
        SysFileTemplateCreateDTO attachmentOnly = SysFileTemplateCreateDTO.builder()
            .businessModule("sales").businessType("order")
            .templateType(FileTemplateType.IMPORT).code("attach-ocr").name("单据回单")
            .purpose("order.attachment").allowedFormats(List.of(FileFormat.PDF))
            .maxFiles(2).maxFileMb(10).headerRow(1).build();
        assertThat(service.create(attachmentOnly)).isEqualTo(5L);
        verify(repository).save(argThat(template -> template.getLocale().equals("zh-CN")
            && template.getFileId() == null
            && ImportTemplateConfig.parse(template.getConfig()).purpose().equals("order.attachment")));

        // 检查未知用途、不支持的格式、文件数超限、未设置表格行数上限和模板语言不符的情况
        assertRejected(() -> service.create(importCreate("bad", List.of(FileFormat.XLSX), 100, 1)),
            "import.importer.invalid");
        assertRejected(() -> service.create(importCreate("order.create", List.of(FileFormat.PDF), 100, 1)),
            "file-template.import.format.invalid");
        assertRejected(() -> service.create(attachmentOnly.toBuilder().maxFiles(null).build()),
            "file-template.import.max-files.invalid");
        assertRejected(() -> service.create(importCreate("order.create", List.of(FileFormat.XLSX), null, 1)),
            "file-template.import.max-rows.invalid");
        assertRejected(() -> service.create(attachmentOnly.toBuilder().locale("en-US").build()),
            "file-template.locale.invalid");
    }

    @Test
    void createAndUpdateUseTheSameImportAndDatasetConfigRules() {
        SysFileTemplateAssembler assembler = Mappers.getMapper(SysFileTemplateAssembler.class);
        SysFileTemplateCreateDTO create = SysFileTemplateCreateDTO.builder()
            .purpose("order.create").allowedFormats(List.of(FileFormat.XLSX))
            .maxFiles(2).maxRows(300).timeField("  createdAt  ").maxSpanDays(90).build();
        SysFileTemplateUpdateDTO update = SysFileTemplateUpdateDTO.builder()
            .purpose("order.create").allowedFormats(List.of(FileFormat.XLSX))
            .maxFiles(2).maxRows(300).timeField("createdAt").maxSpanDays(90).build();

        String config = assembler.toImportConfig(create).toJson();
        assertThat(assembler.toImportConfig(update).toJson()).isEqualTo(config);
        assertThat(ImportTemplateConfig.parse(config)).isEqualTo(ImportTemplateConfig.builder()
            .purpose("order.create").allowedFormats(List.of(FileFormat.XLSX))
            .maxFiles(2).maxRows(300).maxFileMb(10).headerRow(1).build());
        assertThat(assembler.toDatasetConfig(create)).isEqualTo(assembler.toDatasetConfig(update));
        assertThat(assembler.toDatasetConfig(create).timeField()).isEqualTo("createdAt");
        assertThat(assembler.toDatasetConfig(update.toBuilder().timeField("   ").build()).timeField()).isNull();
    }

    @Test
    void availableImportKeepsLimitsAndSampleFlagWhenFileOrPurposeIsUnavailable() {
        SysFileTemplateAssembler assembler = Mappers.getMapper(SysFileTemplateAssembler.class);
        SysFileTemplate template = SysFileTemplate.builder().id(5L).fileId(60L).code("attachment").build();
        ImportTemplateConfig config = ImportTemplateConfig.builder().purpose("order.attachment").maxFiles(2).build();
        SysAvailableTemplateVO view = assembler.toAvailableImport(template, null, config, null);

        assertThat(view.templateType()).isEqualTo(FileTemplateType.IMPORT);
        assertThat(view.hasSampleFile()).isTrue();
        assertThat(view.fileName()).isNull();
        assertThat(view.purpose()).isEqualTo("order.attachment");
        assertThat(view.purposeName()).isNull();
        assertThat(view.scope()).isNull();
        assertThat(view.maxFiles()).isEqualTo(2);
        assertThat(view.maxFileMb()).isEqualTo(10);
        assertThat(view.headerRow()).isOne();
        assertThat(view.variants()).isEmpty();
    }

    @Test
    void availableImportsFilterByScopeAndExposePurposeRules() {
        when(repository.findByWorkspace(TENANT, "sales", "order", FileTemplateType.IMPORT, null)).thenReturn(List.of(
            importRecord(1L, TENANT, "a", "order.create", 0)));
        when(repository.findByWorkspace(null, "sales", "order", FileTemplateType.IMPORT, null)).thenReturn(List.of(
            importRecord(2L, null, "a", "order.create", 1),
            importRecord(3L, null, "b", "order.create", 1),
            importRecord(4L, null, "c", "order.attachment", 1)));
        when(files.getInternalFileMap(any(), any())).thenReturn(Map.of());
        var query = SysFileTemplateAvailableQueryDTO.builder()
            .businessModule("sales").businessType("order")
            .templateType(FileTemplateType.IMPORT).purpose(ImportScope.LIST).build();

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasPermission("sls:order:import")).thenReturn(true);
            assertThat(service.listAvailable(query))
                .extracting(SysAvailableTemplateVO::code, SysAvailableTemplateVO::purpose,
                    SysAvailableTemplateVO::scope, SysAvailableTemplateVO::hasSampleFile)
                .containsExactly(tuple("b", "order.create", ImportScope.LIST, false));

            SysFileTemplate platformAllowed = importRecord(3L, null, "b", "order.create", 1);
            SysFileTemplate platformOverridden = importRecord(2L, null, "a", "order.create", 1);
            when(repository.findById(null, 3L)).thenReturn(platformAllowed);
            when(repository.findById(null, 2L)).thenReturn(platformOverridden);
            when(repository.existsGroup(TENANT, "sales", "order", FileTemplateType.IMPORT, "a")).thenReturn(true);
            assertThat(service.requireImportTemplate(TENANT, 3L, "order.create").getId()).isEqualTo(3L);
            assertRejected(() -> service.requireImportTemplate(TENANT, 2L, "order.create"),
                "import.template.invalid");

            stp.when(() -> StpUtil.hasPermission("sls:order:import")).thenReturn(false);
            assertThatThrownBy(() -> service.listAvailable(query)).isInstanceOfSatisfying(BizException.class,
                error -> assertThat(error.getResultCode()).isEqualTo(ResultCode.FORBIDDEN));
        }
    }

    @Test
    void documentTemplatesEnforceLocaleIsolationAndSameLocalePdfSource() {
        service.create(documentCreate("zh-CN", FileFormat.HTML, "<p>{{order.billNo}}</p>", null));
        verify(repository).save(argThat(t -> "zh-CN".equals(t.getLocale()) && t.getFileFormat() == FileFormat.HTML));

        // 只有中文 HTML 模板时，不能用它生成英文 PDF
        assertRejected(() -> service.create(documentCreate("en-US", FileFormat.PDF, null, FileFormat.HTML)),
            "file.template.source.invalid");

        SysFileTemplate zhHtml = documentRecord(7L, TENANT, "zh-CN", FileFormat.HTML, 1);
        SysFileTemplate enHtml = documentRecord(8L, TENANT, "en-US", FileFormat.HTML, 1);
        SysFileTemplate enPdf = documentRecord(9L, TENANT, "en-US", FileFormat.PDF, 1);
        when(repository.findGroup(TENANT, "sales", "order", FileTemplateType.DOCUMENT, "invoice", "zh-CN"))
            .thenReturn(List.of(zhHtml));
        when(repository.findGroup(TENANT, "sales", "order", FileTemplateType.DOCUMENT, "invoice", "en-US"))
            .thenReturn(List.of(enHtml, enPdf));

        // 英文 PDF 只阻止删除它依赖的英文 HTML，不影响同编码的中文 HTML
        when(repository.findById(TENANT, 7L)).thenReturn(zhHtml);
        when(repository.removeByIdAndVersion(TENANT, 7L, 0)).thenReturn(true);
        service.remove(7L, 0);
        verify(repository).removeByIdAndVersion(TENANT, 7L, 0);

        when(repository.findById(TENANT, 8L)).thenReturn(enHtml);
        assertRejected(() -> service.remove(8L, 0), "file.template.source.in-use");
        assertThatThrownBy(() -> service.remove(8L, 1)).isInstanceOfSatisfying(BizException.class,
            error -> assertThat(error.getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE));

        // 编辑模板时不能修改语言
        assertRejected(() -> service.update(8L, new SysFileTemplateUpdateDTO("Invoice", null, "zh-CN",
            null, 0, 0, 1, null, "<p>{{order.billNo}}</p>", null, null,
            null, null, null, null, null, null, null, null, null, 0)),
            "file-template.locale.immutable");
    }

    @Test
    void snapshotMatchesExactLocaleAndTranslatesLabelsAndFooterMeta() {
        SysFileTemplate zhHtml = documentRecord(7L, TENANT, "zh-CN", FileFormat.HTML, 1);
        SysFileTemplate enHtml = documentRecord(8L, TENANT, "en-US", FileFormat.HTML, 1);
        when(repository.findGroup(TENANT, "sales", "order", FileTemplateType.DOCUMENT, "invoice", null))
            .thenReturn(List.of(zhHtml, enHtml));
        when(repository.existsVersion(TENANT, 8L, 0)).thenReturn(true);

        List<SysFileTemplate> enGroup = service.getEffectiveGroup(exporter, "invoice", "en-US");
        assertThat(enGroup).containsExactly(enHtml);

        var snapshot = service.snapshot(exporter, enGroup, List.of(FileFormat.HTML), "en-US", null, null);
        assertThat(snapshot.locale()).isEqualTo("en-US");
        assertThat(snapshot.businessName()).isEqualTo("Sales order");
        assertThat(snapshot.labels()).containsKey("order.billType");

        Map<String, Object> model = SysFileTemplateService.model(snapshot, Map.of("order", Map.of("billNo", "SO-12")),
            "SO-12");
        assertThat(model).containsKey("label");
        assertThat(model.get("meta")).isEqualTo(Map.of("businessName", "Sales order", "recordNo", "SO-12"));

        // 请求的语言版本缺失时直接报错，不使用其他语言的模板
        assertRejected(() -> service.snapshot(exporter, enGroup, List.of(FileFormat.HTML), "zh-CN", null, null),
            "export.format.invalid");
    }

    @Test
    void datasetInspectAndCreateValidateLockedFormulaColumnsAndTimeFields() throws Exception {
        byte[] sample = new ClassPathResource("file-templates-test/order-list.xlsx").getContentAsByteArray();
        var inspected = service.inspectDataset("sales", "order", "order-list.xlsx", sample);
        assertThat(inspected.valid()).isTrue();
        assertThat(inspected.headerRow()).isEqualTo(3);
        assertThat(inspected.dataRow()).isEqualTo(4);
        assertThat(inspected.columns()).isNotEmpty();

        uploaded(300L, "order-list.xlsx", sample);
        // 时间字段和列配置有效时可以创建模板
        SysFileTemplateCreateDTO validDto = SysFileTemplateCreateDTO.builder()
            .businessModule("sales").businessType("order")
            .templateType(FileTemplateType.DATASET).code("order-export").locale("zh-CN")
            .name("订单明细").fileFormat(FileFormat.XLSX).fileId(300L)
            .columns(inspected.columns()).timeField("createdAt").maxSpanDays(90).build();
        service.create(validDto);
        verify(repository).save(argThat(t -> t.getTemplateType() == FileTemplateType.DATASET
            && DatasetTemplateConfig.parse(t.getConfig()).maxSpanDays() == 90));

        // 时间字段未声明或日期跨度无效时拒绝保存
        assertRejected(() -> service.create(validDto.toBuilder().timeField("paidAt").build()),
            "file-template.dataset.time-field.invalid");
        assertRejected(() -> service.create(validDto.toBuilder().maxSpanDays(0).build()),
            "file-template.dataset.max-span-days.invalid");

        // 保存数据模板时不能解除公式列及其引用列的锁定
        byte[] formulaXlsx = workbook(List.of(
            List.of("单号", "金额", "含税金额"),
            List.of("{records.order.billNo}", "{records.order.amount}", "=B2*1.13")));
        // 写入公式单元格，避免把等号开头的普通文本误当成公式
        try (var wb = new org.apache.poi.xssf.usermodel.XSSFWorkbook()) {
            var sheet = wb.createSheet("Data");
            var h = sheet.createRow(0);
            h.createCell(0).setCellValue("单号");
            h.createCell(1).setCellValue("金额");
            h.createCell(2).setCellValue("含税");
            var d = sheet.createRow(1);
            d.createCell(0).setCellValue("{records.order.billNo}");
            d.createCell(1).setCellValue("{records.order.amount}");
            d.createCell(2).setCellFormula("B2*1.13");
            var out = new ByteArrayOutputStream();
            wb.write(out);
            formulaXlsx = out.toByteArray();
        }
        uploaded(301L, "formula.xlsx", formulaXlsx);
        var formulaInspected = service.inspectDataset("sales", "order", "formula.xlsx", formulaXlsx);
        assertThat(formulaInspected.columns()).extracting(ExportDatasetColumnDTO::letter, ExportDatasetColumnDTO::locked)
            .containsExactly(tuple("A", false), tuple("B", true), tuple("C", true));

        List<ExportDatasetColumnDTO> tampered = formulaInspected.columns().stream()
            .map(col -> col.letter().equals("B") ? ExportDatasetColumnDTO.builder()
                .key(col.key()).header(col.header()).letter(col.letter())
                .optional(true).defaultSelected(true).locked(false).build() : col)
            .toList();
        assertRejected(() -> service.create(validDto.toBuilder().code("formula-tpl").fileId(301L)
            .columns(tampered).build()), "file-template.dataset.columns.locked");
    }

    @Test
    void availableDatasetsAggregateVariantsAndLocalizeTimeFieldLabel() {
        SysFileTemplate zhDataset = SysFileTemplate.builder()
            .businessModule("sales").businessType("order")
            .templateType(FileTemplateType.DATASET).code("order-export").locale("zh-CN")
            .name("订单明细").fileFormat(FileFormat.XLSX).fileId(300L)
            .config(DatasetTemplateConfig.builder()
                .columns(List.of(ExportDatasetColumnDTO.builder().key("order.billNo").header("单号")
                    .letter("A").optional(false).defaultSelected(true).locked(false).build()))
                .timeField("createdAt").maxSpanDays(90).build().toJson())
            .archiveFile(0).sort(10).status(1).tenantId(null).build();
        zhDataset.setId(41L);

        SysFileTemplate enDataset = SysFileTemplate.builder()
            .businessModule("sales").businessType("order")
            .templateType(FileTemplateType.DATASET).code("order-export").locale("en-US")
            .name("Order Lines").fileFormat(FileFormat.CSV).fileId(301L)
            .config(DatasetTemplateConfig.builder()
                .columns(List.of(ExportDatasetColumnDTO.builder().key("order.billNo").header("Bill No")
                    .letter("A").optional(true).defaultSelected(true).locked(false).build()))
                .timeField("createdAt").maxSpanDays(30).build().toJson())
            .archiveFile(0).sort(10).status(1).tenantId(null).build();
        enDataset.setId(42L);

        when(repository.findWithPlatform(TENANT, "sales", "order", FileTemplateType.DATASET))
            .thenReturn(List.of(zhDataset, enDataset));

        var query = SysFileTemplateAvailableQueryDTO.builder()
            .businessModule("sales").businessType("order")
            .templateType(FileTemplateType.DATASET).build();
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasPermission("sls:order:export-data")).thenReturn(true);
            List<SysAvailableTemplateVO> result = service.listAvailable(query);
            assertThat(result).hasSize(1);
            SysAvailableTemplateVO item = result.getFirst();
            assertThat(item.variants()).extracting(SysAvailableVariantVO::locale, SysAvailableVariantVO::name)
                .containsExactly(tuple("zh-CN", "订单明细"), tuple("en-US", "Order Lines"));
            SysAvailableFormatVO zhFmt = item.variants().getFirst().formats().getFirst();
            assertThat(zhFmt.templateId()).isEqualTo(41L);
            assertThat(zhFmt.timeField()).isEqualTo("createdAt");
            assertThat(zhFmt.timeFieldLabel()).isNotBlank();
            assertThat(zhFmt.maxSpanDays()).isEqualTo(90);
        }
    }

    @Test
    void exportBusinessFieldsAndPurposesRespectPermissionsAndLocalization() {
        List<SysExportBusinessVO> businesses = service.listExportBusinesses();
        assertThat(businesses).extracting(SysExportBusinessVO::businessModule, SysExportBusinessVO::label,
            SysExportBusinessVO::supportsDocument, SysExportBusinessVO::supportsDataset)
            .containsExactly(tuple("sales", "销售订单", true, true));

        List<SysImportPurposeVO> purposes = service.listImportPurposes("sales", "order");
        assertThat(purposes).extracting(SysImportPurposeVO::code, SysImportPurposeVO::scope)
            .containsExactly(tuple("order.create", ImportScope.LIST), tuple("order.attachment", ImportScope.RECORD));
        assertThat(purposes.getFirst().label()).isEqualTo("新增订单");
        assertThat(purposes.getFirst().supportedFormats()).containsExactly(FileFormat.XLSX, FileFormat.CSV);
        assertThatThrownBy(() -> purposes.getFirst().supportedFormats().clear())
            .isInstanceOf(UnsupportedOperationException.class);

        // 模拟当前用户无权查看 secretNote 字段
        @SuppressWarnings("unchecked")
        Exporter<HiddenOrderVO> hiddenExporter = mock(Exporter.class);
        when(hiddenExporter.businessModule()).thenReturn("sales");
        when(hiddenExporter.businessType()).thenReturn("hidden");
        when(hiddenExporter.recordKey()).thenReturn("hiddenOrder");
        when(hiddenExporter.recordType()).thenReturn(HiddenOrderVO.class);
        when(hiddenExporter.customFields()).thenReturn(Map.of());
        when(hiddenExporter.timeFields()).thenReturn(List.of());
        when(hiddenExporter.example()).thenReturn(new HiddenOrderVO("SO-1", "SECRET"));
        when(fieldAuthorizer.getResourceLevels("sales:hidden"))
            .thenReturn(Map.of("secretNote", FieldPermissionLevel.HIDDEN));

        var catalog = mock(FieldPermissionCatalog.class);
        var season = new SysCustomFieldDef();
        season.setFieldType(CustomFieldType.TEXT);
        season.setFieldKey("season");
        season.setLabel("季节");
        when(catalog.listEnabledCustomDefsForResource("sales:hidden")).thenReturn(List.of(season));
        when(fieldAuthorizer.visibleCustomFieldKeys("sales:hidden")).thenReturn(Optional.of(Set.of("season")));
        var builder = new ExportModelBuilder(dictApi, JsonMapper.builder().build(), new StaticMessageSource(),
            catalog, fieldAuthorizer);
        var hiddenService = new SysFileTemplateService(
            new ExporterRegistry(List.of(hiddenExporter)),
            new ImporterRegistry(List.of()),
            mock(OperationLogRecorder.class, RETURNS_MOCKS),
            repository,
            mock(SysTenantRepository.class),
            Mappers.getMapper(SysFileTemplateAssembler.class),
            files,
            mock(SysSettingValueService.class),
            dictApi,
            builder,
            gotenbergClient,
            new TemplateRenderer(gotenbergClient));

        SysExportFieldsVO fields = hiddenService.getExportFields("sales", "hidden", FileTemplateType.DATASET);
        assertThat(fields.variables()).containsOnlyKeys("hiddenOrder.billNo", "hiddenOrder.extFields",
            "hiddenOrder.extFields.season");
        assertThat(fields.labels()).containsOnlyKeys("hiddenOrder.billNo", "hiddenOrder.extFields.season");
        assertThat(builder.labels(hiddenExporter, Locale.US)).doesNotContainKey("hiddenOrder.secretNote");
        @SuppressWarnings("unchecked")
        Map<String, Object> exampleRecord = (Map<String, Object>) fields.example().get("hiddenOrder");
        assertThat(exampleRecord).containsOnlyKeys("billNo", "extFields")
            .containsEntry("extFields", Map.of("season", "DEMO"));
        hiddenService.assertVisibleExportColumns(hiddenExporter, List.of(
            ExportDatasetColumnDTO.builder().key("hiddenOrder.extFields").build(),
            ExportDatasetColumnDTO.builder().key("hiddenOrder.extFields.season").build(),
            ExportDatasetColumnDTO.builder().key("formula.C").build()));

        // 隐藏扩展字段 ext.secret_cost 时，导出列校验必须拦截
        when(fieldAuthorizer.getResourceLevels("sales:hidden"))
            .thenReturn(Map.of("secretNote", FieldPermissionLevel.HIDDEN,
                "ext.secret_cost", FieldPermissionLevel.HIDDEN));
        assertThatThrownBy(() -> hiddenService.assertVisibleExportColumns(hiddenExporter, List.of(
            ExportDatasetColumnDTO.builder().key("hiddenOrder.extFields.secret_cost").header("成本").letter("A")
                .optional(true).defaultSelected(true).locked(false).build())))
            .isInstanceOfSatisfying(BizException.class, ex -> {
                assertThat(ex.getResultCode()).isEqualTo(ResultCode.DATA_PERMISSION_DENIED);
                assertThat(ex.getMessageKey()).isEqualTo("export.data.columns.hidden");
            });

        // 停用字段没有生效规则，旧模板中的路径仍应被拒绝
        when(fieldAuthorizer.getResourceLevels("sales:hidden")).thenReturn(Map.of());
        assertThatThrownBy(() -> hiddenService.assertVisibleExportColumns(hiddenExporter, List.of(
            ExportDatasetColumnDTO.builder().key("records.hiddenOrder.extFields.disabled").build())))
            .isInstanceOfSatisfying(BizException.class, ex ->
                assertThat(ex.getResultCode()).isEqualTo(ResultCode.DATA_PERMISSION_DENIED));
    }

    @Test
    void snapshotLabelsFollowCurrentColumnsEvenWhenAVisibleFieldIsNull() {
        var snapshot = TemplateSnapshotDTO.builder().labels(Map.of(
            "order.remark", "备注", "order.extFields.season", "季节", "order.extFields.cost", "成本")).build();
        Map<String, Object> ext = new HashMap<>();
        ext.put("season", null);
        var model = SysFileTemplateService.model(snapshot, Map.of("order", Map.of("extFields", ext)));
        assertThat(model.get("label")).isEqualTo(Map.of("order", Map.of("extFields", Map.of("season", "季节"))));
    }

    @Test
    void overrideCopiesAllLocalesAndPreviewSupportsWatermarkAndCsvDataset() throws Exception {
        SysFileTemplate platformZh = documentRecord(9L, null, "zh-CN", FileFormat.HTML, 1);
        SysFileTemplate platformEn = documentRecord(10L, null, "en-US", FileFormat.HTML, 1);
        when(repository.findGroup(null, "sales", "order", FileTemplateType.DOCUMENT, "invoice", null))
            .thenReturn(List.of(platformZh, platformEn));
        doAnswer(call -> {
            SysFileTemplate saved = call.getArgument(0);
            saved.setId("en-US".equals(saved.getLocale()) ? 21L : 20L);
            return null;
        }).when(repository).save(any());

        SysFileTemplateGroupOverrideDTO overrideDto = new SysFileTemplateGroupOverrideDTO(
            "sales", "order", FileTemplateType.DOCUMENT, "invoice",
            List.of(new IdVersionDTO(9L, 0), new IdVersionDTO(10L, 0)));
        service.override(overrideDto);
        verify(repository).save(argThat(copy -> "zh-CN".equals(copy.getLocale())));
        verify(repository).save(argThat(copy -> "en-US".equals(copy.getLocale())));

        // 成员集合不完整或版本过期时拒绝覆盖
        assertThatThrownBy(() -> service.override(new SysFileTemplateGroupOverrideDTO(
            "sales", "order", FileTemplateType.DOCUMENT, "invoice", List.of(new IdVersionDTO(9L, 0)))))
            .isInstanceOfSatisfying(BizException.class,
                error -> assertThat(error.getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE));
        assertThatThrownBy(() -> service.override(new SysFileTemplateGroupOverrideDTO(
            "sales", "order", FileTemplateType.DOCUMENT, "invoice",
            List.of(new IdVersionDTO(9L, 0), new IdVersionDTO(10L, 1)))))
            .isInstanceOfSatisfying(BizException.class,
                error -> assertThat(error.getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE));

        when(repository.existsGroup(TENANT, "sales", "order", FileTemplateType.DOCUMENT, "invoice")).thenReturn(true);
        assertRejected(() -> service.override(overrideDto),
            "file.template.code.duplicate");

        // 恢复继承要求提交组内全部租户模板的 ID 与版本号
        SysFileTemplate ownZh = documentRecord(20L, TENANT, "zh-CN", FileFormat.HTML, 1);
        SysFileTemplate ownEn = documentRecord(21L, TENANT, "en-US", FileFormat.HTML, 1);
        when(repository.findGroup(TENANT, "sales", "order", FileTemplateType.DOCUMENT, "invoice", null))
            .thenReturn(List.of(ownZh, ownEn));
        when(repository.removeByIdAndVersion(TENANT, 20L, 0)).thenReturn(true);
        when(repository.removeByIdAndVersion(TENANT, 21L, 0)).thenReturn(true);
        assertThatThrownBy(() -> service.restore(new SysFileTemplateGroupRestoreDTO(
            "sales", "order", FileTemplateType.DOCUMENT, "invoice", List.of(new IdVersionDTO(20L, 0)))))
            .isInstanceOfSatisfying(BizException.class,
                error -> assertThat(error.getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE));
        service.restore(new SysFileTemplateGroupRestoreDTO(
            "sales", "order", FileTemplateType.DOCUMENT, "invoice",
            List.of(new IdVersionDTO(21L, 0), new IdVersionDTO(20L, 0))));
        verify(repository).removeByIdAndVersion(TENANT, 20L, 0);
        verify(repository).removeByIdAndVersion(TENANT, 21L, 0);

        when(repository.findByWorkspace(TENANT, "sales", "order", null, null))
            .thenReturn(List.of(documentRecord(9L, TENANT, "zh-CN", FileFormat.HTML, 1)));
        assertThat(service.listTemplates(new SysFileTemplateQueryDTO("sales", "order", null, null, "invoice")))
            .extracting(SysFileTemplateVO::origin).containsExactly(FileTemplateOrigin.TENANT);

        // 水印角度无效时拒绝预览，通过校验后将完整的 WatermarkDTO 传给 PDF 保护接口
        SysFileTemplateCreateDTO invalidWatermark = documentCreate("zh-CN", FileFormat.HTML, "<p>{{order.billNo}}</p>",
            null).toBuilder().watermark(new WatermarkDTO("机密", null, 15)).build();
        assertRejected(() -> service.preview(invalidWatermark), "file-template.watermark.angle.invalid");

        SysFileTemplate zhHtml = documentRecord(25L, TENANT, "zh-CN", FileFormat.HTML, 1);
        SysFileTemplate zhPdf = documentRecord(26L, TENANT, "zh-CN", FileFormat.PDF, 1);
        when(repository.findGroup(TENANT, "sales", "order", FileTemplateType.DOCUMENT, "invoice", "zh-CN"))
            .thenReturn(List.of(zhHtml, zhPdf));
        byte[] rawPdf = "%PDF-1.4\npreview".getBytes(StandardCharsets.ISO_8859_1);
        byte[] watermarkedPdf = "%PDF-1.4\nmarked".getBytes(StandardCharsets.ISO_8859_1);
        WatermarkDTO watermark = new WatermarkDTO("机密样张", WatermarkLayout.CENTER, 45);
        when(gotenbergClient.convert(eq(FileFormat.HTML), any(), any(), any(), any(), eq(Locale.SIMPLIFIED_CHINESE)))
            .thenReturn(rawPdf);
        when(gotenbergClient.protect(rawPdf, watermark, null)).thenReturn(watermarkedPdf);
        SysFileTemplateCreateDTO pdfPreview = documentCreate("zh-CN", FileFormat.PDF, null, FileFormat.HTML).toBuilder()
            .watermark(watermark).build();
        try (FileContentDTO pdfResult = service.preview(pdfPreview)) {
            assertThat(pdfResult.stream().readAllBytes()).isEqualTo(watermarkedPdf);
        }
        verify(gotenbergClient).protect(rawPdf, watermark, null);

        // CSV 预览文件依次包含 UTF-8 BOM、表头和示例行
        byte[] csvBytes = "单号,金额\n{records.order.billNo},{records.order.amount}\n".getBytes(StandardCharsets.UTF_8);
        uploaded(400L, "orders.csv", csvBytes);
        SysFileTemplateCreateDTO csvPreview = SysFileTemplateCreateDTO.builder()
            .businessModule("sales").businessType("order")
            .templateType(FileTemplateType.DATASET).code("csv-export").locale("zh-CN")
            .name("CSV导出").fileFormat(FileFormat.CSV).fileId(400L)
            .columns(List.of(
                ExportDatasetColumnDTO.builder().key("order.billNo").header("单号").letter("A")
                    .optional(true).defaultSelected(true).locked(false).build(),
                ExportDatasetColumnDTO.builder().key("order.amount").header("金额").letter("B")
                    .optional(true).defaultSelected(true).locked(false).build()))
            .build();
        try (FileContentDTO preview = service.preview(csvPreview)) {
            String csv = new String(preview.stream().readAllBytes(), StandardCharsets.UTF_8);
            assertThat(csv).contains("单号,金额", "SO-12");
        }
    }

    /**
     * 验证调用失败时返回的国际化消息键
     *
     * @param call       用例调用
     * @param messageKey 预期的国际化消息键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private static void assertRejected(ThrowingCallable call, String messageKey) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BizException.class,
            error -> assertThat(error.getMessageKey()).isEqualTo(messageKey));
    }

    /**
     * 构造当前用户刚上传、尚未绑定的文件记录
     *
     * @param id   文件 ID
     * @param name 文件名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private void uploaded(long id, String name) {
        SysFile file = SysFile.builder().id(id).originalName(name).build();
        file.setCreatedBy(USER);
        when(files.getInternalFile(eq(id), eq(TENANT))).thenReturn(file);
        when(files.getInternalFile(anyLong(), eq(null))).thenReturn(null);
    }

    /**
     * 构造带文件内容的可读上传文件
     *
     * @param id      文件 ID
     * @param name    文件名
     * @param content 文件内容字节
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private void uploaded(long id, String name, byte[] content) {
        uploaded(id, name);
        when(files.openInternal(argThat(file -> file != null && Long.valueOf(id).equals(file.getId()))))
            .thenAnswer(_ -> FileContentDTO.builder().stream(new ByteArrayInputStream(content))
                .size(content.length).build());
    }

    /**
     * 生成简单文本工作簿
     *
     * @param rows 行文本列表
     * @return {@code byte[]} XLSX 字节
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private static byte[] workbook(List<List<String>> rows) {
        var output = new ByteArrayOutputStream();
        FesodSheet.write(output).sheet("Orders").doWrite(rows);
        return output.toByteArray();
    }

    /**
     * 构造导入模板新建请求
     *
     * @param purpose        用途编码
     * @param allowedFormats 允许格式列表
     * @param maxRows        最大行数
     * @param headerRow      表头行号
     * @return {@link SysFileTemplateCreateDTO} 新建请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static SysFileTemplateCreateDTO importCreate(String purpose, List<FileFormat> allowedFormats,
                                                         Integer maxRows, Integer headerRow) {
        return SysFileTemplateCreateDTO.builder()
            .businessModule("sales").businessType("order")
            .templateType(FileTemplateType.IMPORT).code("order-imp").name("导入订单")
            .purpose(purpose).allowedFormats(allowedFormats).maxFileMb(10)
            .maxRows(maxRows).headerRow(headerRow).build();
    }

    /**
     * 构造单据模板新建请求
     *
     * @param locale 语言编码
     * @param format 文件格式
     * @param html   HTML 正文
     * @param source PDF 源格式
     * @return {@link SysFileTemplateCreateDTO} 新建请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static SysFileTemplateCreateDTO documentCreate(String locale, FileFormat format,
                                                           String html, FileFormat source) {
        return SysFileTemplateCreateDTO.builder()
            .businessModule("sales").businessType("order")
            .templateType(FileTemplateType.DOCUMENT).code("invoice").locale(locale).name("发票")
            .fileFormat(format).html(html).source(source).build();
    }

    /**
     * 构造测试用导入模板实体
     *
     * @param id       模板 ID
     * @param tenantId 租户 ID
     * @param code     模板编码
     * @param purpose  导入用途编码
     * @param status   状态
     * @return {@link SysFileTemplate} 导入模板实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-13
     */
    private static SysFileTemplate importRecord(Long id, Long tenantId, String code, String purpose, int status) {
        SysFileTemplate template = SysFileTemplate.builder()
            .businessModule("sales").businessType("order")
            .templateType(FileTemplateType.IMPORT).code(code).locale("zh-CN").name(code)
            .config(ImportTemplateConfig.builder().purpose(purpose)
                .allowedFormats(List.of(FileFormat.XLSX)).maxFileMb(10).maxRows(5000).headerRow(1).build().toJson())
            .archiveFile(0).sort(0).status(status).tenantId(tenantId).build();
        template.setId(id);
        template.setVersion(0);
        return template;
    }

    /**
     * 构造测试用单据模板实体
     *
     * @param id       模板 ID
     * @param tenantId 租户 ID
     * @param locale   语言编码
     * @param format   文件格式
     * @param status   状态
     * @return {@link SysFileTemplate} 单据模板实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static SysFileTemplate documentRecord(Long id, Long tenantId, String locale, FileFormat format, int status) {
        ExportTemplateConfig.ExportTemplateConfigBuilder config = ExportTemplateConfig.builder();
        if (format == FileFormat.HTML) {
            config.html("<p>{{order.billNo}}</p>");
        } else if (format == FileFormat.PDF) {
            config.source(FileFormat.HTML);
        }
        SysFileTemplate template = SysFileTemplate.builder()
            .businessModule("sales").businessType("order")
            .templateType(FileTemplateType.DOCUMENT).code("invoice").locale(locale)
            .name("en-US".equals(locale) ? "Invoice" : "发票").fileFormat(format)
            .config(config.build().toJson()).archiveFile(0).sort(0).status(status).tenantId(tenantId).build();
        template.setId(id);
        template.setVersion(0);
        return template;
    }

    /**
     * 测试导出时能否按字段权限隐藏敏感信息
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @FieldPermissionResource(resourceCode = "sales:hidden", labelKey = "sales.hidden", tableKey = "sls_hidden")
    public static class HiddenOrderVO {

        /** 单号 */
        @ExportColumn(label = "sales.order.export.billNo")
        private String billNo;

        /** 受控隐藏字段 */
        @FieldProtected(labelKey = "sales.order.export.remark")
        @ExportColumn(label = "sales.order.export.remark")
        private String secretNote;

        /**
         * 构造隐藏字段测试对象
         *
         * @param billNo     单号
         * @param secretNote 敏感备注
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        public HiddenOrderVO(String billNo, String secretNote) {
            this.billNo = billNo;
            this.secretNote = secretNote;
        }

        /**
         * 示例中包含已停用的字段
         *
         * @return {@link Map} 原始扩展字段
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-20
         */
        @ExportColumn
        public Map<String, Object> getExtFields() {
            return Map.of("disabled", "OLD");
        }

        /**
         * 读取单号
         *
         * @return {@link String} 单号
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        public String getBillNo() {
            return billNo;
        }

        /**
         * 设置单号
         *
         * @param billNo 单号
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        public void setBillNo(String billNo) {
            this.billNo = billNo;
        }

        /**
         * 读取敏感备注
         *
         * @return {@link String} 敏感备注
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        public String getSecretNote() {
            return secretNote;
        }

        /**
         * 设置敏感备注
         *
         * @param secretNote 敏感备注
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-13
         */
        public void setSecretNote(String secretNote) {
            this.secretNote = secretNote;
        }
    }

    /**
     * 声明了多种用途的测试导入器，用于验证权限和导入范围筛选
     *
     * @param purposes 声明的导入用途清单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record TestImporter(List<ImportPurpose> purposes) implements Importer {

        @Override
        public String businessModule() {
            return "sales";
        }

        @Override
        public String businessType() {
            return "order";
        }

        @Override
        public String importPermission() {
            return "sls:order:import";
        }

        @Override
        public ImportResult handle(ImportContext ctx, TaskProgress progress) {
            return ImportResult.ok(0);
        }
    }
}
