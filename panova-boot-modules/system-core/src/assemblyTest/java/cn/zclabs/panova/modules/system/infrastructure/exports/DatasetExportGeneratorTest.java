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

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportDatasetColumnDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportTimeFieldDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportTimeRangeDTO;
import cn.zclabs.panova.modules.system.api.exports.spi.Exporter;
import cn.zclabs.panova.modules.system.infrastructure.exports.DatasetExportGenerator.HalfOpenTimeRange;
import cn.zclabs.panova.modules.system.infrastructure.template.GotenbergClient;
import cn.zclabs.panova.modules.system.infrastructure.template.TemplateRenderer;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证 {@link DatasetExportGenerator} 的列校验、XLSX 删列和重排后的公式引用以及 CSV 输出
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
class DatasetExportGeneratorTest {

    /** 被测的数据导出生成器 */
    private final DatasetExportGenerator generator =
        new DatasetExportGenerator(new TemplateRenderer(mock(GotenbergClient.class)));

    @Test
    void validatesLockedColumnsRelativeOrderAndAllowsLeadingOptionalReorderOrRemoval() {
        List<ExportDatasetColumnDTO> templateColumns = templateColumns();

        // 允许移除前面的可选列，并调整剩余可选列的顺序
        List<ExportDatasetColumnDTO> ordered = DatasetExportGenerator.validateAndOrderColumns(
            templateColumns, List.of("order.qty", "order.billNo", "order.amount", "formula.tax", "formula.total"));
        assertThat(ordered).extracting(ExportDatasetColumnDTO::key)
            .containsExactly("order.qty", "order.billNo", "order.amount", "formula.tax", "formula.total");

        // 不能漏选锁定列
        assertThatThrownBy(() -> DatasetExportGenerator.validateAndOrderColumns(
            templateColumns, List.of("order.billNo", "order.remark", "order.amount", "formula.total")))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("export.data.columns.locked-invalid"));

        // 不能改变锁定列之间的相对顺序
        assertThatThrownBy(() -> DatasetExportGenerator.validateAndOrderColumns(
            templateColumns,
            List.of("order.billNo", "order.remark", "order.qty", "formula.tax", "order.amount", "formula.total")))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("export.data.columns.locked-invalid"));

        // 不能选择未知列或重复选择同一列
        assertThatThrownBy(() -> DatasetExportGenerator.validateAndOrderColumns(
            templateColumns,
            List.of("order.billNo", "order.billNo", "order.amount", "formula.tax", "formula.total")))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("export.data.columns.invalid"));
    }

    @Test
    void validatesTimeSpanAndConvertsLocalDateToHalfOpenInstantRange() {
        Exporter<?> exporter = mock(Exporter.class);
        when(exporter.timeFields()).thenReturn(List.of(
            ExportTimeFieldDTO.builder().key("createdAt").label("创建时间").build(),
            ExportTimeFieldDTO.builder().key("updatedAt").label("更新时间").build()));

        ZoneId shanghai = ZoneId.of("Asia/Shanghai");
        HalfOpenTimeRange range = DatasetExportGenerator.validateAndBuildTimeRange(
            exporter,
            "createdAt",
            7,
            ExportTimeRangeDTO.builder()
                .field("updatedAt")
                .start(LocalDate.of(2026, 12, 1))
                .end(LocalDate.of(2026, 12, 7))
                .build(),
            shanghai);

        assertThat(range.field()).isEqualTo("updatedAt");
        assertThat(range.range()).containsExactly(
            Instant.parse("2026-11-30T16:00:00Z"),
            Instant.parse("2026-12-07T16:00:00Z"));

        assertThatThrownBy(() -> DatasetExportGenerator.validateAndBuildTimeRange(
            exporter,
            "createdAt",
            7,
            ExportTimeRangeDTO.builder()
                .field("deletedAt")
                .start(LocalDate.of(2026, 12, 1))
                .end(LocalDate.of(2026, 12, 3))
                .build(),
            shanghai))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("export.data.time-field.invalid"));

        assertThatThrownBy(() -> DatasetExportGenerator.validateAndBuildTimeRange(
            exporter,
            "createdAt",
            7,
            ExportTimeRangeDTO.builder()
                .field("createdAt")
                .start(LocalDate.of(2026, 12, 1))
                .end(LocalDate.of(2026, 12, 8))
                .build(),
            shanghai))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("export.data.span-exceeded"));

        assertThatThrownBy(() -> DatasetExportGenerator.validateAndBuildTimeRange(
            exporter, "createdAt", 7, null, shanghai))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("export.data.time-range.required"));
    }

    @Test
    void deletesPrecedingOptionalColumnShiftsFormulasWithoutRefErrorAndGeneratesXlsx() throws Exception {
        byte[] templateBytes = buildFormulaXlsxTemplate();
        List<ExportDatasetColumnDTO> templateColumns = templateColumns();
        // 删除 B 列 remark 后，数量列移到 B 列，金额列从 D 列移到 C 列，税额和价税合计公式应同步更新
        List<ExportDatasetColumnDTO> selected = DatasetExportGenerator.validateAndOrderColumns(
            templateColumns, List.of("order.billNo", "order.qty", "order.amount", "formula.tax", "formula.total"));

        byte[] rebuilt = generator.rebuildXlsxColumns(templateBytes, templateColumns, selected);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(rebuilt))) {
            Sheet sheet = wb.getSheetAt(0);
            assertThat(sheet.getMergedRegions()).containsExactly(new CellRangeAddress(0, 0, 0, 4));

            Row headerRow = sheet.getRow(1);
            assertThat(headerRow.getCell(0).getStringCellValue()).isEqualTo("单据号");
            assertThat(headerRow.getCell(1).getStringCellValue()).isEqualTo("数量");
            assertThat(headerRow.getCell(2).getStringCellValue()).isEqualTo("金额");
            assertThat(headerRow.getCell(3).getStringCellValue()).isEqualTo("税额");
            assertThat(headerRow.getCell(4).getStringCellValue()).isEqualTo("价税合计");
            assertThat(headerRow.getCell(5)).isNull();

            Row dataRow = sheet.getRow(2);
            assertThat(dataRow.getCell(3).getCellType()).isEqualTo(CellType.FORMULA);
            assertThat(dataRow.getCell(3).getCellFormula()).isEqualTo("C3*0.13").doesNotContain("#REF!");
            assertThat(dataRow.getCell(4).getCellType()).isEqualTo(CellType.FORMULA);
            assertThat(dataRow.getCell(4).getCellFormula()).isEqualTo("C3+D3").doesNotContain("#REF!");
        }

        // 用重建后的模板导出数据，检查各字段是否仍写入对应列
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        List<Map<String, Object>> batch = List.of(
            Map.of("order", Map.of("billNo", "SO-1001", "qty", 2, "amount", new BigDecimal("100.00"),
                "remark", "已取消列")));
        generator.generate(FileFormat.XLSX, templateBytes, templateColumns, selected, Map.of(),
            List.of(batch).iterator(), output);

        try (XSSFWorkbook filled = new XSSFWorkbook(new ByteArrayInputStream(output.toByteArray()))) {
            Row filledRow = filled.getSheetAt(0).getRow(2);
            assertThat(filledRow.getCell(0).getStringCellValue()).isEqualTo("SO-1001");
            assertThat(filledRow.getCell(1).getNumericCellValue()).isEqualTo(2.0);
            assertThat(filledRow.getCell(2).getNumericCellValue()).isEqualTo(100.0);
        }
    }

    @Test
    void reordersOptionalColumnsInXlsxWithoutBreakingFormulaColumns() throws Exception {
        byte[] templateBytes = buildFormulaXlsxTemplate();
        List<ExportDatasetColumnDTO> templateColumns = templateColumns();
        // 只交换 qty 和 remark，金额、税额和价税合计的列位置不变
        List<ExportDatasetColumnDTO> selected = DatasetExportGenerator.validateAndOrderColumns(
            templateColumns,
            List.of("order.billNo", "order.qty", "order.remark", "order.amount", "formula.tax", "formula.total"));

        byte[] rebuilt = generator.rebuildXlsxColumns(templateBytes, templateColumns, selected);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(rebuilt))) {
            Row headerRow = wb.getSheetAt(0).getRow(1);
            assertThat(headerRow.getCell(1).getStringCellValue()).isEqualTo("数量");
            assertThat(headerRow.getCell(2).getStringCellValue()).isEqualTo("备注");

            Row dataRow = wb.getSheetAt(0).getRow(2);
            assertThat(dataRow.getCell(1).getStringCellValue()).isEqualTo("{records.order.qty}");
            assertThat(dataRow.getCell(2).getStringCellValue()).isEqualTo("{records.order.remark}");
            assertThat(dataRow.getCell(4).getCellFormula()).isEqualTo("D3*0.13");
            assertThat(dataRow.getCell(5).getCellFormula()).isEqualTo("D3+E3");
        }
    }

    @Test
    void generatesCsvInSelectedColumnOrderWithBomAndSafeEscaping() throws Exception {
        List<ExportDatasetColumnDTO> templateColumns = List.of(
            ExportDatasetColumnDTO.builder().key("order.billNo").header("单据号").optional(false).locked(true).build(),
            ExportDatasetColumnDTO.builder().key("order.remark").header("备注").optional(true).locked(false).build(),
            ExportDatasetColumnDTO.builder().key("order.amount").header("金额").optional(true).locked(false).build(),
            ExportDatasetColumnDTO.builder().key("order.createdAt").header("创建时间").optional(true).locked(false).build()
        );
        List<ExportDatasetColumnDTO> selected = DatasetExportGenerator.validateAndOrderColumns(
            templateColumns, List.of("order.billNo", "order.amount", "order.remark", "order.createdAt"));

        List<Map<String, Object>> batch = List.of(
            Map.of("order", Map.of(
                "billNo", "SO-01",
                "amount", new BigDecimal("-50.25"),
                "remark", "=SUM(A1), \"特价\"",
                "createdAt", LocalDateTime.of(2026, 12, 13, 9, 30, 0))));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        generator.generate(FileFormat.CSV, null, templateColumns, selected, Map.of(),
            List.of(batch).iterator(), out);

        String csv = out.toString(StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\uFEFF");
        String[] lines = csv.substring(1).split("\r\n");
        assertThat(lines).containsExactly(
            "单据号,金额,备注,创建时间",
            "SO-01,-50.25,\"'=SUM(A1), \"\"特价\"\"\",2026-12-13 09:30:00");
    }

    /**
     * 构造带公式引用和标题合并单元格的测试 XLSX 模板
     *
     * @return {@code byte[]} XLSX 模板字节
     * @throws Exception 工作簿写出失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static byte[] buildFormulaXlsxTemplate() throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Orders");
            Row title = sheet.createRow(0);
            title.createCell(0).setCellValue("销售订单导出明细");
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 5));

            Row header = sheet.createRow(1);
            header.createCell(0).setCellValue("单据号");
            header.createCell(1).setCellValue("备注");
            header.createCell(2).setCellValue("数量");
            header.createCell(3).setCellValue("金额");
            header.createCell(4).setCellValue("税额");
            header.createCell(5).setCellValue("价税合计");

            Row templateRow = sheet.createRow(2);
            templateRow.createCell(0).setCellValue("{records.order.billNo}");
            templateRow.createCell(1).setCellValue("{records.order.remark}");
            templateRow.createCell(2).setCellValue("{records.order.qty}");
            templateRow.createCell(3).setCellValue("{records.order.amount}");
            templateRow.createCell(4).setCellFormula("D3*0.13");
            templateRow.createCell(5).setCellFormula("D3+E3");

            wb.write(out);
            return out.toByteArray();
        }
    }

    /**
     * 测试模板共六列，A、D、E、F 列锁定，B、C 列可选
     *
     * @return {@link List} 列定义清单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static List<ExportDatasetColumnDTO> templateColumns() {
        return List.of(
            ExportDatasetColumnDTO.builder().key("order.billNo").header("单据号").letter("A")
                .optional(false).defaultSelected(true).locked(true).build(),
            ExportDatasetColumnDTO.builder().key("order.remark").header("备注").letter("B")
                .optional(true).defaultSelected(true).locked(false).build(),
            ExportDatasetColumnDTO.builder().key("order.qty").header("数量").letter("C")
                .optional(true).defaultSelected(true).locked(false).build(),
            ExportDatasetColumnDTO.builder().key("order.amount").header("金额").letter("D")
                .optional(false).defaultSelected(true).locked(true).build(),
            ExportDatasetColumnDTO.builder().key("formula.tax").header("税额").letter("E")
                .optional(false).defaultSelected(true).locked(true).build(),
            ExportDatasetColumnDTO.builder().key("formula.total").header("价税合计").letter("F")
                .optional(false).defaultSelected(true).locked(true).build()
        );
    }
}
