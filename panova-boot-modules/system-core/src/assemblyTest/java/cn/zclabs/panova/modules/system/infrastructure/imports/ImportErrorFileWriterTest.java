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

package cn.zclabs.panova.modules.system.infrastructure.imports;

import cn.zclabs.panova.modules.system.api.imports.dto.ImportErrorDTO;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link ImportErrorFileWriter} 单元测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@DisplayName("导入错误文件生成测试")
class ImportErrorFileWriterTest {

    /**
     * 被测错误文件生成器
     */
    private final ImportErrorFileWriter writer = new ImportErrorFileWriter();

    @Test
    @DisplayName("错误清单支持中英文表头，并按文件名、页码和行号标明错误位置")
    void shouldWriteLocalizedGenericErrorWorkbook() throws IOException {
        List<ImportErrorDTO> errors = List.of(
            new ImportErrorDTO(null, null, null, "模板格式不兼容"),
            new ImportErrorDTO(5, 2, "orders.csv", "金额须大于 0")
        );

        byte[] zhBytes = writer.writeGenericErrors(errors, Locale.SIMPLIFIED_CHINESE);
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(zhBytes))) {
            Sheet sheet = wb.getSheetAt(0);
            assertThat(sheet.getSheetName()).isEqualTo("导入错误");
            assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("位置");
            assertThat(sheet.getRow(0).getCell(1).getStringCellValue()).isEqualTo("失败原因");
            assertThat(sheet.getRow(1).getCell(0).getStringCellValue()).isEqualTo("整份文件");
            assertThat(sheet.getRow(1).getCell(1).getStringCellValue()).isEqualTo("模板格式不兼容");
            assertThat(sheet.getRow(2).getCell(0).getStringCellValue()).isEqualTo("orders.csv · 第 2 页 · 第 5 行");
            assertThat(sheet.getRow(2).getCell(1).getStringCellValue()).isEqualTo("金额须大于 0");
        }

        byte[] enBytes = writer.writeGenericErrors(errors, Locale.US);
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(enBytes))) {
            Sheet sheet = wb.getSheetAt(0);
            assertThat(sheet.getSheetName()).isEqualTo("Import Errors");
            assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Location");
            assertThat(sheet.getRow(0).getCell(1).getStringCellValue()).isEqualTo("Error");
            assertThat(sheet.getRow(1).getCell(0).getStringCellValue()).isEqualTo("Entire file");
            assertThat(sheet.getRow(2).getCell(0).getStringCellValue()).isEqualTo("orders.csv, Page 2, Row 5");
        }
    }

    @Test
    @DisplayName("标注 XLSX 时保留原表内容，标红出错行并合并同一行的错误")
    void shouldAnnotateOriginalXlsxWithHighlightedErrorRows() throws IOException {
        byte[] original;
        try (XSSFWorkbook wb = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("订单");
            sheet.createRow(0).createCell(0).setCellValue("说明行");
            Row header = sheet.createRow(1);
            header.createCell(0).setCellValue("单据类型");
            header.createCell(1).setCellValue("金额");
            Row row3 = sheet.createRow(2);
            row3.createCell(0).setCellValue("标准订单");
            row3.createCell(1).setCellValue(-5);
            Row row4 = sheet.createRow(3);
            row4.createCell(0).setCellValue("标准订单");
            row4.createCell(1).setCellValue(100);
            wb.write(out);
            original = out.toByteArray();
        }

        List<ImportErrorDTO> errors = List.of(
            new ImportErrorDTO(3, null, "orders.xlsx", "金额须大于 0"),
            new ImportErrorDTO(3, null, "orders.xlsx", "备注超长")
        );

        byte[] annotated = writer.annotateXlsx(original, 2, errors, Locale.SIMPLIFIED_CHINESE);
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(annotated))) {
            Sheet sheet = wb.getSheet("订单");
            assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("说明行");
            assertThat(sheet.getRow(1).getCell(2).getStringCellValue()).isEqualTo("失败原因");
            assertThat(sheet.getRow(2).getCell(2).getStringCellValue()).isEqualTo("金额须大于 0；备注超长");
            assertThat(sheet.getRow(2).getCell(0).getCellStyle().getFillPattern())
                .isEqualTo(FillPatternType.SOLID_FOREGROUND);
            assertThat(sheet.getRow(3).getCell(2)).isNull();
            assertThat(sheet.getRow(3).getCell(0).getCellStyle().getFillPattern())
                .isEqualTo(FillPatternType.NO_FILL);
        }
    }

    @Test
    @DisplayName("错误清单与原件标注文件名按语言生成")
    void shouldFormatLocalizedFileNames() {
        assertThat(writer.genericFileName("销售订单导入模板.xlsx", Locale.SIMPLIFIED_CHINESE))
            .isEqualTo("销售订单导入模板_错误清单.xlsx");
        assertThat(writer.genericFileName("Sales Orders", Locale.ENGLISH))
            .isEqualTo("Sales Orders_errors.xlsx");
        assertThat(writer.annotatedFileName("batch-1.xlsx", Locale.SIMPLIFIED_CHINESE))
            .isEqualTo("batch-1_错误标注.xlsx");
        assertThat(writer.annotatedFileName("batch-1.xlsx", Locale.US))
            .isEqualTo("batch-1_annotated.xlsx");
    }
}
