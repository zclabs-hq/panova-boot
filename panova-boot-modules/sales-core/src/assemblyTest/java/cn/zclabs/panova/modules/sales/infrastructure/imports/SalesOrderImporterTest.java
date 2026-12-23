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

package cn.zclabs.panova.modules.sales.infrastructure.imports;

import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.sales.application.assembler.SalesOrderAssembler;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderCreateDTO;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderImportRowDTO;
import cn.zclabs.panova.modules.sales.application.service.SalesOrderService;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.enums.ImportScope;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportContext;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportPurpose;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportResult;
import cn.zclabs.panova.modules.system.api.imports.spi.ImportSourceFile;
import cn.zclabs.panova.modules.system.api.task.spi.TaskProgress;
import cn.zclabs.panova.modules.system.infrastructure.imports.ImportWorkbook;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * {@link SalesOrderImporter} 单元测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-19
 */
@DisplayName("销售订单导入器测试")
class SalesOrderImporterTest {

    /**
     * 模拟销售订单服务
     */
    private SalesOrderService salesOrderService;

    /**
     * 校验器工厂
     */
    private ValidatorFactory validatorFactory;

    /**
     * 被测销售订单导入器
     */
    private SalesOrderImporter importer;

    @BeforeEach
    void setUp() {
        salesOrderService = mock(SalesOrderService.class);
        validatorFactory = Validation.buildDefaultValidatorFactory();
        ImportWorkbook workbookReader = new ImportWorkbook(validatorFactory.getValidator(), null,
            new org.springframework.context.support.ResourceBundleMessageSource() {
                {
                    setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
                    setDefaultEncoding(StandardCharsets.UTF_8.name());
                    setFallbackToSystemLocale(false);
                }
            });
        importer = new SalesOrderImporter(
            workbookReader,
            salesOrderService,
            Mappers.getMapper(SalesOrderAssembler.class)
        );
        DataScopeContextHolder.set(DataScopeContext.scoped());
    }

    @AfterEach
    void tearDown() {
        DataScopeContextHolder.clear();
        validatorFactory.close();
    }

    @Test
    @DisplayName("只支持新增订单，ImportWorkbook 识别的表头和必填列与订单定义一致")
    void shouldDeclareOrderCreatePurpose() {
        assertThat(importer.businessModule()).isEqualTo("sales");
        assertThat(importer.businessType()).isEqualTo("order");
        assertThat(importer.importPermission()).isEqualTo("sls:order:import");
        assertThat(importer.purposes()).containsExactly(new ImportPurpose(
            "order.create",
            "sales.order.import.create",
            ImportScope.LIST,
            List.of(FileFormat.XLSX),
            null
        ));
        assertThat(ImportWorkbook.columns(SalesOrderImportRowDTO.class)).containsExactly("单据类型", "金额", "备注");
        assertThat(ImportWorkbook.requiredColumns(SalesOrderImportRowDTO.class)).containsExactly("单据类型", "金额");
    }

    @Test
    @DisplayName("所有行通过校验后，在原子写入回调中按写权限批量创建订单")
    @SuppressWarnings("unchecked")
    void shouldWriteAllOrdersAtomicallyWhenValid() throws IOException {
        byte[] xlsx = createOrderXlsx(List.of(
            List.of("STANDARD", "120.50", "首行"),
            List.of("STANDARD", "80.00", "")
        ));

        AtomicBoolean writeRulesActive = new AtomicBoolean(false);
        doAnswer(invocation -> {
            writeRulesActive.set(DataScopeContextHolder.get().mode() == DataScopeContext.DataScopeMode.SCOPED_WRITE);
            return null;
        }).when(salesOrderService).createBatch(anyList());

        AtomicBoolean atomicInvoked = new AtomicBoolean(false);
        ImportResult result = importer.handle(
            importContext(List.of(sourceFile("orders.xlsx", xlsx)), atomicInvoked),
            mock(TaskProgress.class)
        );

        assertThat(atomicInvoked.get()).isTrue();
        assertThat(writeRulesActive.get()).isTrue();
        assertThat(result.written()).isEqualTo(2);
        assertThat(result.errors()).isEmpty();

        ArgumentCaptor<List<SalesOrderCreateDTO>> captor = ArgumentCaptor.forClass(List.class);
        verify(salesOrderService).createBatch(captor.capture());
        assertThat(captor.getValue()).hasSize(2);
        assertThat(captor.getValue().getFirst().getAmount()).isEqualByComparingTo(new BigDecimal("120.50"));
    }

    @Test
    @DisplayName("任一行校验失败时拒绝整批导入，不调用 createBatch")
    void shouldRejectWholeBatchWhenAnyRowHasErrors() throws IOException {
        byte[] xlsx = createOrderXlsx(List.of(
            List.of("STANDARD", "120.50", "有效行"),
            List.of("非法单据类型", "50.00", "失败行")
        ));

        AtomicBoolean atomicInvoked = new AtomicBoolean(false);
        ImportResult result = importer.handle(
            importContext(List.of(sourceFile("orders.xlsx", xlsx)), atomicInvoked),
            mock(TaskProgress.class)
        );

        assertThat(atomicInvoked.get()).isFalse();
        assertThat(result.written()).isZero();
        assertThat(result.errors()).hasSize(1);
        assertThat(result.errors().getFirst().row()).isEqualTo(3);
        assertThat(result.errors().getFirst().file()).isEqualTo("orders.xlsx");
        verify(salesOrderService, never()).createBatch(anyList());
    }

    @Test
    @DisplayName("写入异常从原子写入回调中抛出，整批订单回滚")
    void shouldPropagateExceptionDuringAtomicWrite() throws IOException {
        byte[] xlsx = createOrderXlsx(List.of(List.of("STANDARD", "120.50", "有效行")));
        doThrow(BizException.i18n("sales.order.bill-type.invalid")).when(salesOrderService).createBatch(anyList());

        AtomicBoolean atomicInvoked = new AtomicBoolean(false);
        assertThatThrownBy(() -> importer.handle(
            importContext(List.of(sourceFile("orders.xlsx", xlsx)), atomicInvoked),
            mock(TaskProgress.class)
        )).isInstanceOf(BizException.class)
            .hasFieldOrPropertyWithValue("messageKey", "sales.order.bill-type.invalid");
        assertThat(atomicInvoked.get()).isTrue();
    }

    private ImportContext importContext(List<ImportSourceFile> files, AtomicBoolean atomicInvoked) {
        return new ImportContext() {
            @Override
            public Long taskId() {
                return 1L;
            }

            @Override
            public Long tenantId() {
                return 1L;
            }

            @Override
            public Long operatorId() {
                return 3L;
            }

            @Override
            public Locale locale() {
                return Locale.SIMPLIFIED_CHINESE;
            }

            @Override
            public Long templateId() {
                return 55L;
            }

            @Override
            public String purpose() {
                return "order.create";
            }

            @Override
            public int headerRow() {
                return 1;
            }

            @Override
            public Integer maxRows() {
                return 5000;
            }

            @Override
            public List<ImportSourceFile> files() {
                return files;
            }

            @Override
            public Long businessId() {
                return null;
            }

            @Override
            public String businessNo() {
                return null;
            }

            @Override
            public String remark() {
                return null;
            }

            @Override
            public Map<String, Object> extra() {
                return Map.of();
            }

            @Override
            public void writeAtomically(Runnable action) {
                atomicInvoked.set(true);
                DataScopeContext previous = DataScopeContextHolder.get();
                try {
                    action.run();
                } finally {
                    DataScopeContextHolder.set(previous);
                }
            }
        };
    }

    private ImportSourceFile sourceFile(String name, byte[] bytes) {
        return new ImportSourceFile() {
            @Override
            public Long fileId() {
                return 10L;
            }

            @Override
            public String originalName() {
                return name;
            }

            @Override
            public String extension() {
                return "xlsx";
            }

            @Override
            public long sizeBytes() {
                return bytes.length;
            }

            @Override
            public InputStream openStream() {
                return new ByteArrayInputStream(bytes);
            }
        };
    }

    private byte[] createOrderXlsx(List<List<String>> rows) throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("订单");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("单据类型");
            header.createCell(1).setCellValue("金额");
            header.createCell(2).setCellValue("备注");
            for (int i = 0; i < rows.size(); i++) {
                Row row = sheet.createRow(i + 1);
                List<String> values = rows.get(i);
                row.createCell(0).setCellValue(values.get(0));
                row.createCell(1).setCellValue(values.get(1));
                if (values.size() > 2) {
                    row.createCell(2).setCellValue(values.get(2));
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }
}
