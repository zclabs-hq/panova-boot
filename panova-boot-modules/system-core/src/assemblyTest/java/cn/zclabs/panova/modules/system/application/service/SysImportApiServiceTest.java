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

import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.FileTemplateType;
import cn.zclabs.panova.modules.system.api.enums.ImportScope;
import cn.zclabs.panova.modules.system.api.imports.dto.ImportSubmitCommandDTO;
import cn.zclabs.panova.modules.system.api.imports.dto.ImportUploadDTO;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportContext;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportPurpose;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportResult;
import cn.zclabs.panova.modules.system.api.imports.spi.Importer;
import cn.zclabs.panova.modules.system.api.task.dto.TaskSubmitCommandDTO;
import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;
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
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link SysImportApiService} 单元测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-19
 */
@DisplayName("统一导入应用服务测试")
class SysImportApiServiceTest {

    /**
     * 测试租户 ID
     */
    private static final long TENANT = 1L;

    /**
     * 测试模板 ID
     */
    private static final long TEMPLATE_ID = 55L;

    /**
     * 模拟任务仓储
     */
    private SysTaskRepository taskRepository;

    /**
     * 模拟文件服务
     */
    private SysFileService files;

    /**
     * 模拟系统设置服务
     */
    private SysSettingValueService settings;

    /**
     * 模拟任务服务
     */
    private SysTaskService tasks;

    /**
     * 模拟模板服务
     */
    private SysFileTemplateService templates;

    /**
     * 记录是否执行了单据权限校验
     */
    private AtomicBoolean writeRulesSeenDuringLookup;

    /**
     * 被测导入应用服务
     */
    private SysImportApiService service;

    @BeforeEach
    void setUp() {
        WorkspaceTestSupport.bindUser(new UserContext(
            3L, "u3", "用户3", null, null, List.of(), List.of(), List.of(),
            null, null, List.of(), TENANT, null, List.of(), List.of(),
            Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null
        ));
        WorkspaceTestSupport.enter(TENANT);
        DataScopeContextHolder.set(DataScopeContext.scoped());
        LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);

        taskRepository = mock(SysTaskRepository.class);
        files = mock(SysFileService.class);
        settings = mock(SysSettingValueService.class);
        tasks = mock(SysTaskService.class);
        templates = mock(SysFileTemplateService.class);
        writeRulesSeenDuringLookup = new AtomicBoolean(false);

        when(settings.getExcelSetting(TENANT)).thenReturn(ExcelSetting.defaultSetting());
        when(settings.getFileUploadSetting(TENANT)).thenReturn(FileUploadSetting.defaultSetting());

        AtomicLong fileSeq = new AtomicLong(100L);
        when(files.create(any(), any())).thenAnswer(invocation -> {
            var dto = invocation.getArgument(0, cn.zclabs.panova.modules.system.application.dto.file.SysFileUploadDTO.class);
            long id = fileSeq.incrementAndGet();
            return SysFileVO.builder().id(id).version(0).originalName(dto.name()).sizeBytes(128L).build();
        });
        when(tasks.submit(any())).thenReturn(901L);

        Importer orders = new TestOrderImporter(writeRulesSeenDuringLookup);
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messageSource.setDefaultEncoding(StandardCharsets.UTF_8.name());

        service = new SysImportApiService(
            new ImporterRegistry(List.of(orders)),
            taskRepository,
            files,
            templates,
            settings,
            tasks,
            new FileSignatureValidator(),
            messageSource
        );
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
        DataScopeContextHolder.clear();
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    @DisplayName("无导入权限时不查询单据，也不保存文件")
    void shouldRejectWhenPermissionDenied() throws IOException {
        SysFileTemplate template = importTemplate("order.create", List.of(FileFormat.XLSX), null, 10, 0);
        when(templates.requireImportTemplateById(TENANT, TEMPLATE_ID)).thenReturn(template);
        byte[] xlsx = validXlsx();

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.checkPermission("sls:order:import"))
                .thenThrow(new NotPermissionException("sls:order:import"));

            assertThatThrownBy(() -> service.submit(
                ImportSubmitCommandDTO.builder().templateId(TEMPLATE_ID).build(),
                "orders.xlsx",
                xlsx.length,
                new ByteArrayInputStream(xlsx)
            )).isInstanceOf(NotPermissionException.class);
        }

        verify(files, never()).create(any(), any());
        verify(tasks, never()).submit(any());
    }

    @Test
    @DisplayName("按单据导入时必须提供 businessId，按写权限调用 lookupRecord 并按模板设置存档")
    void shouldEnforceRecordScopeLookupAndArchiveFlag() throws IOException {
        SysFileTemplate archiveTemplate = importTemplate("order.attach", List.of(FileFormat.XLSX, FileFormat.CSV), 2, 10, 1);
        when(templates.requireImportTemplateById(TENANT, TEMPLATE_ID)).thenReturn(archiveTemplate);
        byte[] xlsx = validXlsx();

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            assertThatThrownBy(() -> service.submit(
                ImportSubmitCommandDTO.builder().templateId(TEMPLATE_ID).build(),
                "a.xlsx",
                xlsx.length,
                new ByteArrayInputStream(xlsx)
            )).isInstanceOf(BizException.class)
                .hasFieldOrPropertyWithValue("messageKey", "import.record.required");

            Long taskId = service.submit(
                ImportSubmitCommandDTO.builder()
                    .templateId(TEMPLATE_ID)
                    .businessId(66L)
                    .remark("补充明细")
                    .extra(Map.of("source", "dialog"))
                    .build(),
                List.of(
                    new ImportUploadDTO("first.xlsx", xlsx.length, new ByteArrayInputStream(xlsx)),
                    new ImportUploadDTO("second.csv", 12L, new ByteArrayInputStream("col\nval\n".getBytes(StandardCharsets.UTF_8)))
                )
            );
            assertThat(taskId).isEqualTo(901L);
            stp.verify(() -> StpUtil.checkPermission("sls:order:import"), times(2));
        }

        assertThat(writeRulesSeenDuringLookup.get()).isTrue();

        ArgumentCaptor<TaskSubmitCommandDTO> taskCaptor = ArgumentCaptor.forClass(TaskSubmitCommandDTO.class);
        verify(tasks).submit(taskCaptor.capture());
        TaskSubmitCommandDTO submitted = taskCaptor.getValue();
        assertThat(submitted.businessNo()).isEqualTo("SO-66");
        assertThat(submitted.businessModule()).isEqualTo("sales");
        assertThat(submitted.businessType()).isEqualTo("order");
        assertThat(submitted.businessId()).isEqualTo(66L);

        ImportTaskPayloadDTO payload = (ImportTaskPayloadDTO) submitted.payload();
        assertThat(payload.purpose()).isEqualTo("order.attach");
        assertThat(payload.sourceIds()).containsExactly(101L, 102L);
        assertThat(payload.remark()).isEqualTo("补充明细");
        assertThat(payload.extra()).containsEntry("source", "dialog");
        assertThat(payload.locale()).isEqualTo("zh-CN");
        assertThat(payload.timeZone()).isEqualTo(TimeZones.DEFAULT_ID);

        verify(files).bind(101L, SystemFileTypes.TASK_RESULT, 901L, "first.xlsx", 0);
        verify(files).bind(102L, SystemFileTypes.TASK_RESULT, 901L, "second.csv", 0);
        // 开启存档后，两份原件分别另存为单据附件，合计调用四次 create
        verify(files, times(4)).create(any(), any());
        verify(files).create(argThat(dto ->
            "sales".equals(dto.businessModule())
                && "order".equals(dto.businessType())
                && Long.valueOf(66L).equals(dto.businessId())
                && "SO-66".equals(dto.businessNo())
                && "first.xlsx".equals(dto.name())), any());
    }

    @Test
    @DisplayName("检查文件数、单个文件大小、允许的扩展名、文件签名和并发任务数")
    void shouldValidateCountsSizeFormatSignatureAndConcurrency() throws IOException {
        byte[] xlsx = validXlsx();
        try (MockedStatic<StpUtil> ignored = mockStatic(StpUtil.class)) {
            // 1. 数量超限
            when(templates.requireImportTemplateById(TENANT, TEMPLATE_ID))
                .thenReturn(importTemplate("order.attach", List.of(FileFormat.XLSX), 1, 10, 0));
            assertThatThrownBy(() -> service.submitMultipart(
                ImportSubmitCommandDTO.builder().templateId(TEMPLATE_ID).businessId(10L).build(),
                List.of(multipart("a.xlsx", xlsx), multipart("b.xlsx", xlsx))
            )).isInstanceOf(BizException.class)
                .hasFieldOrPropertyWithValue("messageKey", "import.file.count-exceeded");

            // 2. 即使模板允许 CSV，平台上传白名单移除 CSV 后也不能导入
            when(templates.requireImportTemplateById(TENANT, TEMPLATE_ID))
                .thenReturn(importTemplate("order.attach", List.of(FileFormat.XLSX, FileFormat.CSV), 5, 10, 0));
            when(settings.getFileUploadSetting(TENANT)).thenReturn(
                FileUploadSetting.builder()
                    .allowedExtensions(List.of("xlsx"))
                    .maxSizeMb(100)
                    .maxShareDays(7)
                    .thumbnailEnabled(true)
                    .zipMaxFiles(10)
                    .zipMaxSizeMb(100)
                    .build()
            );
            assertThatThrownBy(() -> service.submitMultipart(
                ImportSubmitCommandDTO.builder().templateId(TEMPLATE_ID).businessId(10L).build(),
                List.of(multipart("rows.csv", "a,b\n1,2\n".getBytes(StandardCharsets.UTF_8)))
            )).isInstanceOf(BizException.class)
                .hasFieldOrPropertyWithValue("messageKey", "import.file.format-invalid");
            when(settings.getFileUploadSetting(TENANT)).thenReturn(FileUploadSetting.defaultSetting());

            // 3. 按实际读取的字节数检查 maxFileMb，声明的大小偏小也不能绕过限制
            when(templates.requireImportTemplateById(TENANT, TEMPLATE_ID))
                .thenReturn(importTemplate("order.create", List.of(FileFormat.XLSX), null, 1, 0));
            byte[] over1Mb = new byte[1024 * 1024 + 64];
            assertThatThrownBy(() -> service.submit(
                ImportSubmitCommandDTO.builder().templateId(TEMPLATE_ID).build(),
                "huge.xlsx",
                100L,
                new ByteArrayInputStream(over1Mb)
            )).isInstanceOf(BizException.class)
                .hasFieldOrPropertyWithValue("messageKey", "import.file.size-exceeded");

            // 4. 扩展名为 XLSX 但内容是 DOCX 时，签名校验应拒绝该文件
            byte[] docxBytes = fakeDocx();
            assertThatThrownBy(() -> service.submit(
                ImportSubmitCommandDTO.builder().templateId(TEMPLATE_ID).build(),
                "disguised.xlsx",
                docxBytes.length,
                new ByteArrayInputStream(docxBytes)
            )).isInstanceOf(BizException.class)
                .hasFieldOrPropertyWithValue("messageKey", "import.signature.invalid");

            // 5. 并发任务数达到上限时不保存原件
            when(taskRepository.countActive(eq(TENANT), eq(3L), any()))
                .thenReturn((long) ExcelSetting.defaultSetting().maxConcurrent());
            assertThatThrownBy(() -> service.submit(
                ImportSubmitCommandDTO.builder().templateId(TEMPLATE_ID).build(),
                "ok.xlsx",
                xlsx.length,
                new ByteArrayInputStream(xlsx)
            )).isInstanceOf(BizException.class)
                .hasFieldOrPropertyWithValue("messageKey", "task.concurrent.limit");
        }

        verify(files, never()).create(any(), any());
        verify(tasks, never()).submit(any());
    }

    private SysFileTemplate importTemplate(String purpose, List<FileFormat> formats, Integer maxFiles,
                                           int maxFileMb, int archiveFile) {
        ImportTemplateConfig config = ImportTemplateConfig.builder()
            .purpose(purpose)
            .allowedFormats(formats)
            .maxFiles(maxFiles)
            .maxFileMb(maxFileMb)
            .maxRows(5000)
            .headerRow(1)
            .build();
        SysFileTemplate template = new SysFileTemplate();
        template.setId(TEMPLATE_ID);
        template.setName("订单导入模板");
        template.setBusinessModule("sales");
        template.setBusinessType("order");
        template.setTemplateType(FileTemplateType.IMPORT);
        template.setArchiveFile(archiveFile);
        template.setConfig(config.toJson());
        return template;
    }

    private MockMultipartFile multipart(String name, byte[] bytes) {
        return new MockMultipartFile("files", name, "application/octet-stream", bytes);
    }

    private byte[] validXlsx() throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            workbook.createSheet("S").createRow(0).createCell(0).setCellValue("Header");
            workbook.write(out);
            return out.toByteArray();
        }
    }

    private byte[] fakeDocx() throws IOException {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             ZipOutputStream zos = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            zos.putNextEntry(new ZipEntry("[Content_Types].xml"));
            zos.write("""
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Override PartName="/word/document.xml"
                    ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
                </Types>
                """.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            return out.toByteArray();
        }
    }

    /**
     * 同一业务支持两种用途的测试导入器
     *
     * @param writeRulesSeen 是否在写权限范围内调用了 lookupRecord
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private record TestOrderImporter(AtomicBoolean writeRulesSeen) implements Importer {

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
        public List<ImportPurpose> purposes() {
            return List.of(
                new ImportPurpose("order.create", "sales.order.import.create", ImportScope.LIST,
                    List.of(FileFormat.XLSX), null),
                new ImportPurpose("order.attach", "sales.order.import.create", ImportScope.RECORD,
                    List.of(FileFormat.XLSX, FileFormat.CSV), 3)
            );
        }

        @Override
        public String lookupRecord(Long businessId) {
            writeRulesSeen.set(DataScopeContextHolder.get().mode() == DataScopeContext.DataScopeMode.SCOPED_WRITE);
            return "SO-" + businessId;
        }

        @Override
        public ImportResult handle(ImportContext ctx, TaskProgress progress) {
            return ImportResult.ok(0);
        }
    }
}
